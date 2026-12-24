package com.omes.quicklogin;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class AccountList {
    private final List<Account> accounts = new ArrayList<Account>();

    List<Account> all() {
        return new ArrayList<Account>(accounts);
    }

    Account get(String id) {
        int i = indexOf(id);
        return i < 0 ? null : accounts.get(i);
    }

    void put(Account account) {
        int i = indexOf(account.id);
        if (i < 0) accounts.add(account);
        else accounts.set(i, account);
    }

    void remove(String id) {
        int i = indexOf(id);
        if (i >= 0) accounts.remove(i);
    }

    private int indexOf(String id) {
        for (int i = 0; i < accounts.size(); i++) if (accounts.get(i).id.equals(id)) return i;
        return -1;
    }

    String toJson() throws JSONException {
        JSONArray array = new JSONArray();
        for (Account a : accounts) {
            array.put(new JSONObject().put("id", a.id).put("name", a.name).put("studentId", a.studentId)
                    .put("password", a.password).put("otherPassword", a.otherPassword));
        }
        return array.toString();
    }

    static AccountList fromJson(String json) throws JSONException {
        AccountList list = new AccountList();
        if (json.isEmpty()) return list;
        JSONArray array = new JSONArray(json);
        for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.getJSONObject(i);
            list.put(new Account(o.getString("id"), o.getString("name"), o.getString("studentId"),
                    o.getString("password"), o.getString("otherPassword")));
        }
        return list;
    }
}
