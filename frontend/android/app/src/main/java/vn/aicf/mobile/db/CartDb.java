package vn.aicf.mobile.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.model.Menu;

// Phiếu gọi món nháp lưu trong SQLite của máy: tắt app mở lại vẫn còn các món đang chọn dở.
public class CartDb extends SQLiteOpenHelper {

    public static class Line {
        public String key;
        public long productId;
        public String name;
        public long price;
        public int quantity;
        public String note;
        public String optionIds;
        public String optionsText;
        public long optionsPrice;

        public long total() {
            return (price + optionsPrice) * quantity;
        }
    }

    public CartDb(Context context) {
        super(context, "aicf_local.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE cart_items (target TEXT NOT NULL, line_key TEXT NOT NULL, product_id INTEGER, name TEXT,"
                + " price INTEGER, quantity INTEGER, note TEXT, option_ids TEXT, options_text TEXT, options_price INTEGER,"
                + " PRIMARY KEY (target, line_key))");
        db.execSQL("CREATE TABLE drafts (target TEXT PRIMARY KEY, request_id TEXT)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS cart_items");
        db.execSQL("DROP TABLE IF EXISTS drafts");
        onCreate(db);
    }

    public List<Line> lines(String target) {
        List<Line> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT line_key, product_id, name, price, quantity, note, option_ids, options_text, options_price"
                        + " FROM cart_items WHERE target = ? ORDER BY rowid", new String[]{target})) {
            while (c.moveToNext()) {
                Line l = new Line();
                l.key = c.getString(0);
                l.productId = c.getLong(1);
                l.name = c.getString(2);
                l.price = c.getLong(3);
                l.quantity = c.getInt(4);
                l.note = c.getString(5);
                l.optionIds = c.getString(6);
                l.optionsText = c.getString(7);
                l.optionsPrice = c.getLong(8);
                out.add(l);
            }
        }
        return out;
    }

    public void add(String target, Menu.Product p, List<Menu.Option> chosen) {
        List<Long> ids = new ArrayList<>();
        List<String> names = new ArrayList<>();
        long extra = 0;
        for (Menu.Option o : chosen) {
            ids.add(o.id);
            names.add(o.name);
            extra += o.price;
        }
        ids.sort(Long::compare);
        String optionIds = joinIds(ids);
        String key = p.id + "|" + optionIds;
        int quantity = 1;
        for (Line l : lines(target)) {
            if (l.key.equals(key)) {
                quantity = Math.min(99, l.quantity + 1);
            }
        }
        ContentValues v = new ContentValues();
        v.put("target", target);
        v.put("line_key", key);
        v.put("product_id", p.id);
        v.put("name", p.name);
        v.put("price", p.price);
        v.put("quantity", quantity);
        v.put("option_ids", optionIds);
        v.put("options_text", names.isEmpty() ? null : String.join(", ", names));
        v.put("options_price", extra);
        SQLiteDatabase db = getWritableDatabase();
        if (db.update("cart_items", v, "target = ? AND line_key = ?", new String[]{target, key}) == 0) {
            db.insert("cart_items", null, v);
        }
        changed(target);
    }

    public void setQuantity(String target, String key, int quantity) {
        SQLiteDatabase db = getWritableDatabase();
        if (quantity <= 0) {
            db.delete("cart_items", "target = ? AND line_key = ?", new String[]{target, key});
        } else {
            ContentValues v = new ContentValues();
            v.put("quantity", Math.min(99, quantity));
            db.update("cart_items", v, "target = ? AND line_key = ?", new String[]{target, key});
        }
        changed(target);
    }

    public void setNote(String target, String key, String note) {
        ContentValues v = new ContentValues();
        v.put("note", note == null || note.trim().isEmpty() ? null : note.trim());
        getWritableDatabase().update("cart_items", v, "target = ? AND line_key = ?", new String[]{target, key});
        changed(target);
    }

    public void clear(String target) {
        getWritableDatabase().delete("cart_items", "target = ?", new String[]{target});
        changed(target);
    }

    // Gửi lại đúng phiếu cũ (mất mạng, bấm 2 lần) dùng lại mã cũ để máy chủ không tạo đơn trùng;
    // phiếu đổi thì mã mới.
    public String requestId(String target) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT request_id FROM drafts WHERE target = ?", new String[]{target})) {
            if (c.moveToFirst()) {
                return c.getString(0);
            }
        }
        String id = UUID.randomUUID().toString();
        ContentValues v = new ContentValues();
        v.put("target", target);
        v.put("request_id", id);
        getWritableDatabase().insert("drafts", null, v);
        return id;
    }

    private void changed(String target) {
        getWritableDatabase().delete("drafts", "target = ?", new String[]{target});
    }

    public static List<Map<String, Object>> toRequest(List<Line> lines) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (Line l : lines) {
            List<Long> ids = new ArrayList<>();
            if (l.optionIds != null && !l.optionIds.isEmpty()) {
                for (String s : l.optionIds.split(",")) {
                    ids.add(Long.parseLong(s));
                }
            }
            items.add(ApiClient.body("productId", l.productId, "quantity", l.quantity, "note", l.note, "optionIds", ids));
        }
        return items;
    }

    private static String joinIds(List<Long> ids) {
        StringBuilder sb = new StringBuilder();
        for (Long id : ids) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(id);
        }
        return sb.toString();
    }
}
