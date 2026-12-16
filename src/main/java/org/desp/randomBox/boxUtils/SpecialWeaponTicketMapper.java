package org.desp.randomBox.boxUtils;

import net.Indyuce.mmoitems.MMOItems;
import net.Indyuce.mmoitems.api.Type;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.desp.randomBox.database.SpecialWeaponStorageRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 크레이트 보상으로 나온 특수무기를 실물 대신 "특수무기 획득권" 아이템으로 치환하는 매퍼.
 * key: 공백 제거된 무기 이름 / value: 획득권 MMOItems ID
 */
public class SpecialWeaponTicketMapper {

    /** 획득권 MMOItems ID -> 지급할 특수무기 MMOItems ID (+0 강화) */
    private static final Map<String, String> TICKET_TO_WEAPON = new HashMap<>();

    private static final Map<String, String> WEAPON_TO_TICKET = new LinkedHashMap<>();
    private static final Map<String, Type> TICKET_TYPE_CACHE = new HashMap<>();
    private static final Map<String, Type> WEAPON_TYPE_CACHE = new HashMap<>();
    private static final List<String> KEYS_LONGEST_FIRST = new ArrayList<>();

    private static final String WEAPON_ID_PREFIX = "특수무기_";

    /** 특수무기가 보관함에 적립되었을 때 플레이어에게 보내는 안내. */
    public static final String STORED_MESSAGE = "#FFD3A8[특수무기] #A8E6B8획득한 특수무기는 보관함에 보관되었습니다. §7(/특수무기)";

    static {
        WEAPON_TO_TICKET.put("폭파광", "기타_특수무기획득권_폭파광");
        WEAPON_TO_TICKET.put("무한의포션", "기타_특수무기획득권_무한의포션");
        WEAPON_TO_TICKET.put("바람의검", "기타_특수무기획득권_바람의검");
        WEAPON_TO_TICKET.put("호루스의눈", "기타_특수무기획득권_호루스의눈");
        WEAPON_TO_TICKET.put("라이트소드", "기타_특수무기획득권_라이트소드");
        WEAPON_TO_TICKET.put("라이트스피어", "기타_특수무기획득권_라이트스피어");
        WEAPON_TO_TICKET.put("배틀댄서", "기타_특수무기획득권_배틀댄서");
        WEAPON_TO_TICKET.put("사이안스피어", "기타_특수무기획득권_사이안스피어");
        WEAPON_TO_TICKET.put("아이언헬버드", "기타_특수무기획득권_아이언헬버드");
        WEAPON_TO_TICKET.put("윈드시클", "기타_특수무기획득권_윈드시클");
        WEAPON_TO_TICKET.put("허리케인보우", "기타_특수무기획득권_허리케인보우");
        WEAPON_TO_TICKET.put("마나보우", "기타_특수무기획득권_마나보우");
        WEAPON_TO_TICKET.put("익스플로즈", "기타_특수무기획득권_익스플로즈");
        WEAPON_TO_TICKET.put("적수정검", "기타_특수무기획득권_적수정검");
        WEAPON_TO_TICKET.put("트릭오어트릿", "기타_특수무기획득권_트릭오어트릿");
        WEAPON_TO_TICKET.put("하드글래스스피어", "기타_특수무기획득권_하드글래스스피어");
        WEAPON_TO_TICKET.put("헤카테_화염", "기타_특수무기획득권_헤카테_화염");
        WEAPON_TO_TICKET.put("헤카테_얼음", "기타_특수무기획득권_헤카테_얼음");
        WEAPON_TO_TICKET.put("래피드보우", "기타_특수무기획득권_래피드보우");
        WEAPON_TO_TICKET.put("레드나이프", "기타_특수무기획득권_레드나이프");
        WEAPON_TO_TICKET.put("스톰사이드", "기타_특수무기획득권_스톰사이드");
        WEAPON_TO_TICKET.put("에너지소드", "기타_특수무기획득권_에너지소드");
        WEAPON_TO_TICKET.put("헤븐리해머", "기타_특수무기획득권_헤븐리해머");
        WEAPON_TO_TICKET.put("게브", "기타_특수무기획득권_게브");
        WEAPON_TO_TICKET.put("미트라", "기타_특수무기획득권_미트라");
        WEAPON_TO_TICKET.put("발두르", "기타_특수무기획득권_발두르");
        WEAPON_TO_TICKET.put("보이드사이드", "기타_특수무기획득권_보이드사이드");
        WEAPON_TO_TICKET.put("아이언피스트", "기타_특수무기획득권_아이언피스트");
        WEAPON_TO_TICKET.put("아이온", "기타_특수무기획득권_아이온");
        WEAPON_TO_TICKET.put("프로스트소드", "기타_특수무기획득권_프로스트소드");

        KEYS_LONGEST_FIRST.addAll(WEAPON_TO_TICKET.keySet());
        KEYS_LONGEST_FIRST.sort((a, b) -> b.length() - a.length());

        // 획득권 -> 특수무기 역방향. 지급은 항상 +0 강화 등급으로 한다.
        for (Map.Entry<String, String> entry : WEAPON_TO_TICKET.entrySet()) {
            TICKET_TO_WEAPON.put(entry.getValue(), WEAPON_ID_PREFIX + entry.getKey() + "0");
        }
    }

    /**
     * 특수무기 아이템이면 매칭되는 획득권 ItemStack을 반환, 아니면 null.
     * 수량은 원본과 동일하게 맞춘다.
     */
    public static ItemStack toTicket(ItemStack original) {
        if (original == null) return null;

        if (!isSpecialWeapon(original)) return null;
        String ticketId = findTicketId(original);
        if (ticketId == null) return null;

        // 이미 획득권 자체인 경우 치환하지 않음
        String mmoId = MMOItems.getID(original);
        if (mmoId != null && mmoId.contains("특수무기획득권")) return null;

        ItemStack ticket = createTicket(ticketId);
        if (ticket == null) return null;

        ticket.setAmount(original.getAmount());
        return ticket;
    }

    /** 특수무기 실물인지 확인한다. MMOItems ID 가 "특수무기_" 로 시작하거나 이름에 [특수무기] 가 붙어 있어야 한다. */
    public static boolean isSpecialWeapon(ItemStack item) {
        if (item == null) return false;
        String id = MMOItems.getID(item);
        if (id != null && id.startsWith(WEAPON_ID_PREFIX)) return true;
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.hasDisplayName() && normalize(meta.getDisplayName()).contains("[특수무기]");
    }

    /**
     * 지급할 아이템 중 특수무기와 획득권은 EtCetera 특수무기 보관함(/특수무기)에 개수로 적립하고,
     * 나머지 아이템만 rest 에 담아 돌려준다. 적립한 무기는 stored 에 "무기 이름 -> 개수"로 담긴다.
     */
    public static StoreResult storeToStorage(Player player, List<ItemStack> items) {
        StoreResult result = new StoreResult();
        for (ItemStack item : items) {
            if (item == null) continue;
            String storageName = storageNameOfItem(item);
            if (storageName == null) {
                result.rest.add(item);
                continue;
            }
            SpecialWeaponStorageRepository.getInstance().add(
                    player.getUniqueId().toString(), player.getName(), storageName, item.getAmount());
            result.stored.merge(storageName, item.getAmount(), Integer::sum);
        }
        return result;
    }

    /**
     * 특수무기 실물이나 획득권이면 보관함에 쓰는 무기 이름을, 아니면 null 을 돌려준다.
     * 획득권 MMOItems 아이템이 없어도 이름을 찾을 수 있도록 아이템을 새로 만들지 않는다.
     */
    public static String storageNameOfItem(ItemStack item) {
        if (item == null) return null;
        String id = MMOItems.getID(item);
        if (isTicket(id)) return storageNameOf(id);
        if (!isSpecialWeapon(item)) return null;
        String ticketId = findTicketId(item);
        return ticketId == null ? null : storageNameOf(ticketId);
    }

    public static final class StoreResult {
        public final List<ItemStack> rest = new ArrayList<>();
        public final Map<String, Integer> stored = new LinkedHashMap<>();

        public boolean hasStored() {
            return !stored.isEmpty();
        }
    }

    /**
     * 획득권 MMOItems ID 면 EtCetera 특수무기 보관함에 쓰는 무기 이름("기타_특수무기획득권_" 뒤 부분), 아니면 null.
     */
    public static String storageNameOf(String mmoItemId) {
        if (!isTicket(mmoItemId)) return null;
        return mmoItemId.substring("기타_특수무기획득권_".length());
    }

    /** 해당 MMOItems ID 가 등록된 특수무기 획득권인지 여부 */
    public static boolean isTicket(String mmoItemId) {
        return mmoItemId != null && TICKET_TO_WEAPON.containsKey(mmoItemId);
    }

    /**
     * 획득권 MMOItems ID 로 지급할 특수무기(+0) ItemStack 을 생성한다.
     * 등록되지 않은 획득권이거나 MMOItems 에 무기가 없으면 null.
     */
    public static ItemStack toWeapon(String ticketId) {
        String weaponId = TICKET_TO_WEAPON.get(ticketId);
        if (weaponId == null) return null;

        Type cached = WEAPON_TYPE_CACHE.get(weaponId);
        if (cached != null) {
            return MMOItems.plugin.getItem(cached, weaponId);
        }

        for (Type type : MMOItems.plugin.getTypes().getAll()) {
            ItemStack item = MMOItems.plugin.getItem(type, weaponId);
            if (item != null) {
                WEAPON_TYPE_CACHE.put(weaponId, type);
                return item;
            }
        }
        return null;
    }

    private static String findTicketId(ItemStack item) {
        String name = null;
        if (item.getItemMeta() != null && item.getItemMeta().hasDisplayName()) {
            name = item.getItemMeta().getDisplayName();
        }
        String normalizedName = normalize(name);
        String normalizedId = normalize(MMOItems.getID(item));

        for (String key : KEYS_LONGEST_FIRST) {
            if (normalizedName.contains(key) || normalizedId.contains(key)) {
                return WEAPON_TO_TICKET.get(key);
            }
        }
        return null;
    }

    private static ItemStack createTicket(String ticketId) {
        Type cached = TICKET_TYPE_CACHE.get(ticketId);
        if (cached != null) {
            return MMOItems.plugin.getItem(cached, ticketId);
        }

        for (Type type : MMOItems.plugin.getTypes().getAll()) {
            ItemStack item = MMOItems.plugin.getItem(type, ticketId);
            if (item != null) {
                TICKET_TYPE_CACHE.put(ticketId, type);
                return item;
            }
        }
        return null;
    }

    private static String normalize(String s) {
        if (s == null) return "";
        return s.replaceAll("§x(§[0-9a-fA-F]){6}", "")
                .replaceAll("§.", "")
                .replace(" ", "");
    }
}
