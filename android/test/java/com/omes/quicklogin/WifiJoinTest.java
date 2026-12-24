package com.omes.quicklogin;

import static org.junit.Assert.*;
import com.omes.quicklogin.WifiJoin.State;
import java.util.*;
import org.junit.Test;

public class WifiJoinTest {
    static class FakeWifi implements Wifi {
        boolean location = true, on = true, ownsSaved = true, addWorks = true, inRange = true, network = true, allowed = true;
        String security = Wifi.OPEN, connected;
        List<Integer> saved = new ArrayList<Integer>();
        List<String> log = new ArrayList<String>();
        public boolean locationOn() { return location; }
        public boolean isOn() { return on; }
        public boolean allowed() { return allowed; }
        public void turnOn() { log.add("turnOn"); on = true; }
        public List<Integer> saved(String ssid) { return new ArrayList<Integer>(saved); }
        public boolean forget(int id) {
            log.add("forget " + id);
            if (!allowed || !ownsSaved || !saved.removeAll(Collections.singleton(id))) return false;
            connected = null; return true;
        }
        public String connectedTo() { return connected; }
        public String security(String ssid) { return inRange ? security : null; }
        public int add(String ssid, String user, String password) {
            log.add("add " + ssid + (user == null ? "" : " as " + user + "/" + password));
            if (!allowed || !addWorks) return -1;
            saved.add(9); return 9;
        }
        public void connect(int id) { log.add("connect " + id); if (inRange) connected = "Student-5G"; }
        public boolean hasNetwork() { return network; }
    }
    final FakeWifi w = new FakeWifi();

    State run(int seconds) {
        WifiJoin j = new WifiJoin(w, "Student-5G", "ABC1", "pw", 0);
        State s = State.WORKING;
        for (long t = 0; t <= seconds * 1000L && s == State.WORKING; t += 500) s = j.next(t);
        return s;
    }

    @Test public void forgetsThenAddsThenJoins() {
        w.saved.add(4); w.connected = "Student-5G";
        assertEquals(State.JOINED, run(60));
        assertEquals(Arrays.asList("forget 4", "add Student-5G", "connect 9"), w.log);
    }
    @Test public void forgetsOnceWhenAndroidListsTheSameNetworkTwice() { // Android 12 and newer: once for WPA2, once for WPA3
        w.saved.add(4); w.saved.add(4); w.connected = "Student-5G";
        assertEquals(State.JOINED, run(60));
        assertEquals(Arrays.asList("forget 4", "add Student-5G", "connect 9"), w.log);
    }
    @Test public void joinsWhenNothingWasSaved() {
        assertEquals(State.JOINED, run(60));
        assertEquals(Arrays.asList("add Student-5G", "connect 9"), w.log);
    }
    @Test public void turnsWifiOnFirst() {
        w.on = false;
        assertEquals(State.JOINED, run(60));
        assertEquals("turnOn", w.log.get(0));
    }
    @Test public void saysWhenWifiWillNotTurnOn() {
        final FakeWifi stuck = new FakeWifi() { public void turnOn() { log.add("turnOn"); } };
        stuck.on = false;
        WifiJoin j = new WifiJoin(stuck, "Student-5G", "ABC1", "pw", 0);
        assertEquals(State.WORKING, j.next(0));
        assertEquals(State.WORKING, j.next(5000));
        assertEquals(State.TURN_ON_WIFI, j.next(10001));
        assertEquals(1, stuck.log.size());
    }
    @Test public void asksToForgetByHandWhenThePhoneSavedIt() {
        w.saved.add(4); w.ownsSaved = false;
        assertEquals(State.FORGET_BY_HAND, run(60));
        assertFalse(w.log.contains("add Student-5G"));
    }
    @Test public void saysThePhoneIsBlockingTheAppWhenNothingIsSavedButAddingIsRefused() {
        w.addWorks = false;
        assertEquals(State.BLOCKED, run(60));
    }
    @Test public void saysThePhoneIsBlockingTheAppRatherThanAskingToForget() {
        w.saved.add(4); w.allowed = false;
        assertEquals("forgetting by hand would not help", State.BLOCKED, run(60));
    }
    @Test public void needsLocation() {
        w.location = false;
        assertEquals(State.TURN_ON_LOCATION, run(60));
        assertTrue(w.log.isEmpty());
    }
    @Test public void joinsWithTheAccountsOwnLogin() {
        w.security = Wifi.LOGIN; w.saved.add(4); w.connected = "Student-5G";
        assertEquals(State.JOINED, run(60));
        assertEquals(Arrays.asList("forget 4", "add Student-5G as ABC1/pw", "connect 9"), w.log);
    }
    @Test public void stopsThePhoneRetryingALoginThatDoesNotWork() {
        w.security = Wifi.LOGIN; w.network = false;
        assertEquals(State.CHECK_LOGIN, run(60));
        assertEquals("forget 9", w.log.get(w.log.size() - 1));
        assertTrue(w.saved.isEmpty());
    }
    @Test public void aSlowJoinStillCounts() {
        w.security = Wifi.LOGIN; w.network = false;
        WifiJoin j = new WifiJoin(w, "Student-5G", "ABC1", "pw", 0);
        for (long t = 0; t < 30000; t += 500) assertEquals(State.WORKING, j.next(t));
        w.network = true;
        assertEquals(State.JOINED, j.next(30000));
    }
    @Test public void leavesTheSavedNetworkAloneWhenOutOfRange() {
        w.inRange = false; w.saved.add(4);
        assertEquals(State.NOT_FOUND, run(60));
        assertTrue("nothing is forgotten", w.log.isEmpty());
    }
    @Test public void waitsForTheFirstScan() {
        final FakeWifi slow = new FakeWifi() {
            int asked;
            public String security(String ssid) { return ++asked < 10 ? null : Wifi.LOGIN; }
        };
        WifiJoin j = new WifiJoin(slow, "Student-5G", "ABC1", "pw", 0);
        State s = State.WORKING;
        for (long t = 0; t <= 60000 && s == State.WORKING; t += 500) s = j.next(t);
        assertEquals(State.JOINED, s);
    }
    @Test public void saysWhenInRangeButWillNotConnect() {
        w.network = false;
        assertEquals(State.FAILED, run(60));
    }
    @Test public void refusesAKindOfNetworkItDoesNotKnow() {
        w.security = "[WPA2-PSK-CCMP][ESS]"; w.saved.add(4);
        assertEquals(State.UNSUPPORTED, run(60));
        assertTrue("nothing is forgotten", w.log.isEmpty());
    }
}
