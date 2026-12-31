package com.whatshub.app;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Local persistent registry for linked WhatsApp Web account slots.
 * All writes happen strictly in the main process to avoid multi-process race conditions.
 */
public class AccountStore {
    public static final int MAX_SLOTS = 8;
    private static final String PREFS_NAME = "whatshub_prefs";
    private static final String KEY_ACCOUNTS = "accounts_json";
    private static final String KEY_DARK_MODE = "dark_mode";

    private final SharedPreferences prefs;

    public AccountStore(Context context) {
        this.prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public boolean isDarkMode() {
        return prefs.getBoolean(KEY_DARK_MODE, true);
    }

    public void setDarkMode(boolean darkMode) {
        prefs.edit().putBoolean(KEY_DARK_MODE, darkMode).apply();
    }

    public List<AccountModel> loadAll() {
        List<AccountModel> list = new ArrayList<>();
        String raw = prefs.getString(KEY_ACCOUNTS, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                list.add(AccountModel.fromJson(arr.getJSONObject(i)));
            }
        } catch (JSONException ignored) {
            return new ArrayList<>();
        }
        return list;
    }

    public void saveAll(List<AccountModel> accounts) {
        JSONArray arr = new JSONArray();
        for (AccountModel model : accounts) {
            try {
                arr.put(model.toJson());
            } catch (JSONException ignored) {
                // Skip invalid entry
            }
        }
        prefs.edit().putString(KEY_ACCOUNTS, arr.toString()).apply();
    }

    public int findNextFreeSlot() {
        List<AccountModel> existing = loadAll();
        Set<Integer> used = new HashSet<>();
        for (AccountModel acc : existing) {
            used.add(acc.slot);
        }
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (!used.contains(i)) return i;
        }
        return -1;
    }

    public AccountModel findById(String id) {
        for (AccountModel acc : loadAll()) {
            if (acc.id.equals(id)) return acc;
        }
        return null;
    }

    public void upsert(AccountModel model) {
        List<AccountModel> all = loadAll();
        boolean found = false;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id.equals(model.id)) {
                all.set(i, model);
                found = true;
                break;
            }
        }
        if (!found) {
            all.add(model);
        }
        saveAll(all);
    }

    public void deleteById(String id) {
        List<AccountModel> all = loadAll();
        List<AccountModel> kept = new ArrayList<>();
        for (AccountModel acc : all) {
            if (!acc.id.equals(id)) {
                kept.add(acc);
            }
        }
        saveAll(kept);
    }
}
