package com.omes.quicklogin;

import org.json.JSONException;
import org.json.JSONObject;

/** What assets/page.js saw on the current web page. */
final class Page {
    final String origin, error;
    final boolean login, empty, ready, extra;

    Page(String origin, boolean login, boolean empty, boolean ready, boolean extra, String error) {
        this.origin = origin;
        this.login = login;
        this.empty = empty;
        this.ready = ready;
        this.extra = extra;
        this.error = error;
    }

    static Page parse(String json) {
        if (json == null || json.equals("null")) return null;
        try {
            JSONObject o = new JSONObject(json);
            return new Page(o.getString("origin"), o.getBoolean("login"), o.getBoolean("empty"),
                    o.getBoolean("ready"), o.getBoolean("extra"), o.getString("error"));
        } catch (JSONException e) {
            return null;
        }
    }
}
