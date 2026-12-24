package com.omes.quicklogin;

/** Forgets one Wi-Fi network, adds it again and joins it. Call next() a few times a second. */
final class WifiJoin {
    enum State {
        WORKING, JOINED, TURN_ON_WIFI, TURN_ON_LOCATION, NOT_FOUND, UNSUPPORTED, NEEDS_PASSWORD, FORGET_BY_HAND, CHECK_PASSWORD, FAILED
    }
    private enum Step { TURN_ON, LOOK, FORGET, LEAVE, JOIN }

    private final Wifi wifi;
    private final String ssid, password;
    private Step step = Step.TURN_ON;
    private long since;
    private boolean askedOn, retried, locked;
    private int id;

    /** @param password the one everybody uses for this network; empty when not known */
    WifiJoin(Wifi wifi, String ssid, String password, long now) {
        this.wifi = wifi;
        this.ssid = ssid;
        this.password = password;
        this.since = now;
    }

    State next(long now) {
        switch (step) {
            case TURN_ON:
                if (!wifi.locationOn()) return State.TURN_ON_LOCATION;
                if (!wifi.isOn()) {
                    if (!askedOn) wifi.turnOn();
                    askedOn = true;
                    return now - since > 10000 ? State.TURN_ON_WIFI : State.WORKING;
                }
                return go(Step.LOOK, now);
            case LOOK:
                // Settle everything that could stop us before forgetting a network that works.
                String security = wifi.security(ssid);
                if (security == null) return now - since > 15000 ? State.NOT_FOUND : State.WORKING;
                locked = security.equals(Wifi.PASSWORD);
                if (!locked && !security.equals(Wifi.OPEN)) return State.UNSUPPORTED;
                if (locked && password.isEmpty()) return State.NEEDS_PASSWORD;
                return go(Step.FORGET, now);
            case FORGET:
                for (int saved : wifi.saved(ssid)) if (!wifi.forget(saved)) return State.FORGET_BY_HAND;
                return go(Step.LEAVE, now);
            case LEAVE:
                if (ssid.equals(wifi.connectedTo()) && now - since < 6000) return State.WORKING;
                id = wifi.add(ssid, locked ? password : null);
                if (id < 0) return State.FORGET_BY_HAND;
                wifi.connect(id);
                return go(Step.JOIN, now);
            default:
                boolean on = ssid.equals(wifi.connectedTo());
                if (on && wifi.hasNetwork()) return State.JOINED;
                if (now - since > 30000) return locked ? State.CHECK_PASSWORD : State.FAILED;
                if (now - since > 12000 && !retried && !on) {
                    retried = true;
                    wifi.connect(id);
                }
                return State.WORKING;
        }
    }

    private State go(Step next, long now) {
        step = next;
        since = now;
        return State.WORKING;
    }
}
