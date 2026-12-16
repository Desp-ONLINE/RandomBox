package org.desp.randomBox.database;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.UpdateOptions;
import org.bson.Document;

/**
 * EtCetera 특수무기 보관함(/특수무기)에 획득권 개수를 적립한다.
 * EtCetera 의 SpecialWeaponTicketRepository 와 같은 컬렉션(EtCetera.SpecialWeaponTicket)과 문서 형식을 쓴다.
 * 문서 형식 : { uuid, nickname, tickets: { "<무기 이름>": 개수 } }
 */
public class SpecialWeaponStorageRepository {

    private static SpecialWeaponStorageRepository instance;
    private final MongoCollection<Document> collection;

    private SpecialWeaponStorageRepository() {
        DatabaseRegister database = new DatabaseRegister();
        this.collection = database.getMongoClient().getDatabase("EtCetera").getCollection("SpecialWeaponTicket");
    }

    public static SpecialWeaponStorageRepository getInstance() {
        if (instance == null) {
            instance = new SpecialWeaponStorageRepository();
        }
        return instance;
    }

    /** 보유 개수 안에서 최대 amount 개를 빼고, 실제로 뺀 개수를 돌려준다. */
    public int takeUpTo(String uuid, String weaponName, int amount) {
        if (amount <= 0) return 0;
        String field = "tickets." + weaponName;
        Document document = collection.find(new Document("uuid", uuid)).first();
        Document tickets = document == null ? null : document.get("tickets", Document.class);
        Number owned = tickets == null ? null : tickets.get(weaponName, Number.class);
        int take = Math.min(amount, owned == null ? 0 : owned.intValue());
        if (take <= 0) return 0;
        Document updated = collection.findOneAndUpdate(
                new Document("uuid", uuid).append(field, new Document("$gte", take)),
                new Document("$inc", new Document(field, -take)));
        return updated == null ? 0 : take;
    }

    public void add(String uuid, String nickname, String weaponName, int amount) {
        if (amount <= 0) return;
        collection.updateOne(
                new Document("uuid", uuid),
                new Document("$inc", new Document("tickets." + weaponName, amount))
                        .append("$set", new Document("nickname", nickname)),
                new UpdateOptions().upsert(true));
    }
}
