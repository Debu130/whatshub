package com.whatshub.app;

import org.json.JSONException;
import org.json.JSONObject;

public class AccountModel {
    public String id;
    public int slot;
    public String name;
    public String label;
    public String phone;
    public boolean linked;
    public long lastActiveMs;
    public long createdAtMs;

    public AccountModel(String id, int slot, String name, String label, String phone,
                        boolean linked, long lastActiveMs, long createdAtMs) {
        this.id = id;
        this.slot = slot;
        this.name = name;
        this.label = label;
        this.phone = phone;
        this.linked = linked;
        this.lastActiveMs = lastActiveMs;
        this.createdAtMs = createdAtMs;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("id", id);
        obj.put("slot", slot);
        obj.put("name", name != null ? name : "");
        obj.put("label", label != null ? label : "");
        obj.put("phone", phone != null ? phone : "");
        obj.put("linked", linked);
        obj.put("lastActiveMs", lastActiveMs);
        obj.put("createdAtMs", createdAtMs);
        return obj;
    }

    public static AccountModel fromJson(JSONObject obj) {
        long now = System.currentTimeMillis();
        return new AccountModel(
                obj.optString("id", "wa-" + now),
                obj.optInt("slot", 0),
                obj.optString("name", "WhatsApp Account"),
                obj.optString("label", ""),
                obj.optString("phone", ""),
                obj.optBoolean("linked", false),
                obj.optLong("lastActiveMs", now),
                obj.optLong("createdAtMs", now)
        );
    }

    public String getDisplayName() {
        if (name != null && !name.trim().isEmpty()) return name.trim();
        if (label != null && !label.trim().isEmpty()) return label.trim();
        return "Account " + (slot + 1);
    }
}
