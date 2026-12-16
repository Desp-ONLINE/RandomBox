package org.desp.randomBox.crate;

import com.mongodb.client.MongoCollection;
import org.bson.Document;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.inventory.ItemStack;
import org.desp.randomBox.RandomBox;
import org.desp.randomBox.boxUtils.DateUtils;
import org.desp.randomBox.boxUtils.SpecialWeaponTicketMapper;
import org.desp.randomBox.database.DatabaseRegister;
import org.desp.randomBox.database.ItemDrawRepository;
import org.desp.randomBox.database.SpecialWeaponStorageRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * 뽑기 기록을 기준으로 지급했던 특수무기 획득권(/보물상자 특수무기보상)을 되돌린다.
 *
 * 그 명령어는 두 가지 버전으로 배포되었고, 실행 기록은 RandomBox.OneTimeJob 에 남아 있다.
 *  1. 유저 지정 버전 : _id "special-weapon-ticket-compensation:<uuid>", tickets 에 지급한 개수가 그대로 있다.
 *  2. 전체 지급 버전 : _id "special-weapon-ticket-compensation", 유저별 개수가 없어서 같은 조건으로 로그를 다시 집계한다.
 * 보관함에 남아 있는 개수 안에서만 빼고, 이미 회수하거나 분해해서 모자란 개수는 따로 알려 준다.
 * 되돌린 기록에는 revertedAt 을 남겨 다시 실행해도 두 번 빠지지 않는다.
 */
public final class SpecialWeaponCompensationRevert {

    private static final String JOB_ID = "special-weapon-ticket-compensation";

    private SpecialWeaponCompensationRevert() {
    }

    private static final class Target {
        String name;
        final Map<String, Integer> tickets = new LinkedHashMap<>();
    }

    public static void run(CommandSender sender) {
        sender.sendMessage("§e[상자] 기록으로 지급한 특수무기 획득권을 확인하고 있습니다. 잠시만 기다려 주세요.");
        CrateOpenService.runAsync(() -> {
            try {
                MongoCollection<Document> jobs = new DatabaseRegister().getDatabase().getCollection("OneTimeJob");
                List<Document> pending = new ArrayList<>();
                for (Document job : jobs.find(new Document("_id", new Document("$regex", "^" + JOB_ID))
                        .append("revertedAt", new Document("$exists", false)))) {
                    pending.add(job);
                }
                if (pending.isEmpty()) {
                    tell(sender, "§c[상자] 되돌릴 획득권 지급 기록이 없습니다.");
                    return;
                }
                Bukkit.getScheduler().runTask(RandomBox.getInstance(), () -> {
                    try {
                        Map<String, Target> targets = collect(pending);
                        CrateOpenService.runAsync(() -> {
                            try {
                                revert(sender, jobs, pending, targets);
                            } catch (Throwable t) {
                                fail(sender, t);
                            }
                        });
                    } catch (Throwable t) {
                        fail(sender, t);
                    }
                });
            } catch (Throwable t) {
                fail(sender, t);
            }
        });
    }

    /** 실행 기록마다 지급했던 개수를 uuid 별로 모은다. 아이템을 만들기 때문에 메인 스레드에서 부른다. */
    private static Map<String, Target> collect(List<Document> pending) {
        Map<String, Target> targets = new LinkedHashMap<>();
        Map<String, Map<String, Integer>> rewardCache = new HashMap<>();
        for (Document job : pending) {
            String id = job.getString("_id");
            if (id.startsWith(JOB_ID + ":")) {
                Document tickets = job.get("tickets", Document.class);
                if (tickets == null) continue;
                Target target = targets.computeIfAbsent(job.getString("uuid"), key -> new Target());
                target.name = job.getString("nickname");
                for (Map.Entry<String, Object> entry : tickets.entrySet()) {
                    if (entry.getValue() instanceof Number number) {
                        target.tickets.merge(entry.getKey(), number.intValue(), Integer::sum);
                    }
                }
                continue;
            }
            // 전체 지급 버전은 그때와 같은 조건으로 로그를 다시 집계한다.
            for (Document log : ItemDrawRepository.getInstance().findCompensatedCrateLogs(job.getString("executedAt"))) {
                String usedItem = log.getString("usedItem");
                String uuid = log.getString("uuid");
                if (usedItem == null || uuid == null) continue;
                String crateId = usedItem.substring(usedItem.indexOf(':') + 1);
                String rewardId = log.getString("drawItem");
                Map<String, Integer> weapons = rewardCache.computeIfAbsent(crateId + "|" + rewardId, key -> weaponsOf(crateId, rewardId));
                if (weapons.isEmpty()) continue;
                Target target = targets.computeIfAbsent(uuid, key -> new Target());
                target.name = log.getString("user_id");
                weapons.forEach((weapon, amount) -> target.tickets.merge(weapon, amount, Integer::sum));
            }
        }
        return targets;
    }

    private static void revert(CommandSender sender, MongoCollection<Document> jobs, List<Document> pending, Map<String, Target> targets) {
        Logger logger = RandomBox.getInstance().getLogger();
        // 먼저 되돌림 표시를 남겨 두 번 빠지는 일을 막는다.
        String now = DateUtils.getCurrentTime();
        for (Document job : pending) {
            jobs.updateOne(new Document("_id", job.getString("_id")), new Document("$set", new Document("revertedAt", now)));
        }

        SpecialWeaponStorageRepository storage = SpecialWeaponStorageRepository.getInstance();
        List<String> shortages = new ArrayList<>();
        int takenTotal = 0;
        for (Map.Entry<String, Target> entry : targets.entrySet()) {
            Target target = entry.getValue();
            Map<String, Integer> missing = new LinkedHashMap<>();
            for (Map.Entry<String, Integer> ticket : target.tickets.entrySet()) {
                int taken = storage.takeUpTo(entry.getKey(), ticket.getKey(), ticket.getValue());
                takenTotal += taken;
                if (taken < ticket.getValue()) {
                    missing.put(ticket.getKey(), ticket.getValue() - taken);
                }
            }
            logger.info("[Crate] 특수무기 획득권 기록 보상 철회: " + target.name + " (" + entry.getKey() + ") 지급 " + target.tickets
                    + (missing.isEmpty() ? "" : ", 부족 " + missing));
            if (!missing.isEmpty()) {
                shortages.add(target.name + " §7" + missing);
            }
        }

        int total = takenTotal;
        Bukkit.getScheduler().runTask(RandomBox.getInstance(), () -> {
            sender.sendMessage("§a[상자] 기록 " + pending.size() + "건을 되돌려 " + targets.size() + "명의 보관함에서 획득권 " + total + "개가 회수되었습니다.");
            if (!shortages.isEmpty()) {
                sender.sendMessage("§e[상자] 아래 유저는 이미 회수하거나 분해해서 보관함에 남은 획득권이 모자라 일부만 회수되었습니다.");
                for (String line : shortages) {
                    sender.sendMessage("§7 ㄴ> §f" + line);
                }
            }
        });
    }

    private static Map<String, Integer> weaponsOf(String crateId, String rewardId) {
        Map<String, Integer> result = new LinkedHashMap<>();
        Crate crate = CrateManager.getInstance().getCrate(crateId);
        CrateReward reward = crate == null ? null : crate.getReward(rewardId);
        if (reward == null) {
            return result;
        }
        for (ItemStack item : reward.createItems()) {
            String name = SpecialWeaponTicketMapper.storageNameOfItem(item);
            if (name != null) {
                result.merge(name, item.getAmount(), Integer::sum);
            }
        }
        return result;
    }

    private static void fail(CommandSender sender, Throwable t) {
        RandomBox.getInstance().getLogger().severe("[Crate] 특수무기 획득권 기록 보상 철회 중 오류: " + t);
        t.printStackTrace();
        tell(sender, "§c[상자] 철회 중 오류가 발생했습니다. §7(" + t.getClass().getSimpleName() + ": " + t.getMessage() + ")");
    }

    private static void tell(CommandSender sender, String message) {
        Bukkit.getScheduler().runTask(RandomBox.getInstance(), () -> sender.sendMessage(message));
    }
}
