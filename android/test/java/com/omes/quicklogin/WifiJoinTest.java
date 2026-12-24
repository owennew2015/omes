package com.omes.quicklogin;

import static org.junit.Assert.*;
import com.omes.quicklogin.WifiJoin.State;
import java.util.*;
import org.junit.Test;

public class WifiJoinTest {
    static class FakeWifi implements Wifi {
        boolean location = true, on = true, ownsSaved = true, addWorks = true, inRange = true, network = true, allowed = true, canSave;
        int connections = 1;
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
        public boolean canSave() { return canSave; }
        public int connections() { return connections; }
    }
    final FakeWifi w = new FakeWifi();

    State run(int seconds) {
        WifiJoin j = new WifiJoin(w, "Student-5G", "ABC1", "pw", false, 0);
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
        WifiJoin j = new WifiJoin(stuck, "Student-5G", "ABC1", "pw", false, 0);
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
        WifiJoin j = new WifiJoin(w, "Student-5G", "ABC1", "pw", false, 0);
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
        WifiJoin j = new WifiJoin(slow, "Student-5G", "ABC1", "pw", false, 0);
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

    // Android 11 and newer: when the app may not change the Wi-Fi itself, the phone offers to save the login.

    WifiJoin asked() {
        w.canSave = true; w.allowed = false; w.security = Wifi.LOGIN;
        WifiJoin j = new WifiJoin(w, "Student-5G", "ABC1", "pw", false, 0);
        State s = State.WORKING;
        for (long t = 0; t <= 5000 && s == State.WORKING; t += 500) s = j.next(t);
        assertEquals(State.SAVE, s);
        return j;
    }
    @Test public void letsThePhoneSaveTheLoginInsteadOfAskingToForget() {
        w.saved.add(4); // saved by hand, so the app may not forget it
        WifiJoin j = asked();
        for (long t = 6000; t < 300000; t += 500) assertEquals("no hurry while the person reads", State.WORKING, j.next(t));
        j.answered(true, 300000);
        assertEquals(State.WORKING, j.next(300500));
        w.connected = "Student-5G"; w.connections++;
        assertEquals(State.JOINED, j.next(303000));
    }
    @Test public void letsThePhoneSaveTheLoginWhenAddingIsRefused() {
        WifiJoin j = asked();
        assertTrue(w.saved.isEmpty());
        j.answered(true, 6000);
        w.connected = "Student-5G"; w.connections++;
        assertEquals(State.JOINED, j.next(7000));
    }
    @Test public void doesNotMistakeThePreviousAccountsConnectionForTheNewOne() {
        w.saved.add(4); w.connected = "Student-5G";
        WifiJoin j = asked();
        j.answered(true, 6000);
        assertEquals("still the old connection", State.WORKING, j.next(7000));
        w.connected = null;
        assertEquals(State.WORKING, j.next(9000));
        w.connected = "Student-5G"; w.connections++;
        assertEquals(State.JOINED, j.next(12000));
    }
    @Test public void acceptsAConnectionThatStaysUpBecauseTheLoginIsTheSame() {
        w.saved.add(4); w.connected = "Student-5G";
        WifiJoin j = asked();
        j.answered(true, 6000);
        assertEquals(State.WORKING, j.next(11000));
        assertEquals(State.JOINED, j.next(12500));
    }
    @Test public void saysSoWhenThePersonDoesNotSave() {
        WifiJoin j = asked();
        j.answered(false, 6000);
        assertEquals(State.NOT_SAVED, j.next(6500));
    }
    @Test public void suggestsCheckingTheLoginWhenASavedOneDoesNotJoin() {
        WifiJoin j = asked();
        j.answered(true, 6000);
        w.log.clear();
        assertEquals(State.WORKING, j.next(40000));
        assertEquals(State.CHECK_LOGIN, j.next(46500));
        assertTrue("the phone owns this one, so the app leaves it alone", w.log.isEmpty());
    }

    // Speed

    @Test public void staysConnectedWhenThisAccountIsAlreadyOn() {
        w.saved.add(4); w.connected = "Student-5G";
        assertEquals(State.JOINED, new WifiJoin(w, "Student-5G", "ABC1", "pw", true, 0).next(0));
        assertTrue("nothing is forgotten, saved or asked", w.log.isEmpty());
    }
    @Test public void joinsAgainWhenThisAccountWasOnButTheConnectionIsGone() {
        WifiJoin j = new WifiJoin(w, "Student-5G", "ABC1", "pw", true, 0);
        j.next(0);
        assertEquals(State.JOINED, j.next(250));
        assertEquals(Arrays.asList("add Student-5G", "connect 9"), w.log);
    }
    @Test public void givesTheConnectionAMomentToShowUpButNotForever() {
        w.saved.add(4); w.connected = "Student-5G"; w.network = false;
        WifiJoin j = new WifiJoin(w, "Student-5G", "ABC1", "pw", true, 0);
        assertEquals(State.WORKING, j.next(1000));
        assertTrue(w.log.isEmpty());
        j.next(2500);
        assertEquals("forget 4", w.log.get(0));
    }
    @Test public void asksToSaveAtOnce() {
        w.canSave = true; w.allowed = false; w.saved.add(4); w.connected = "Student-5G";
        assertEquals(State.SAVE, new WifiJoin(w, "Student-5G", "ABC1", "pw", false, 0).next(0));
    }
    @Test public void doesNotWaitToLeaveANetworkItDidNotForget() {
        w.canSave = true; w.allowed = false; w.connected = "Student-5G"; // the phone may not list what it saved itself
        assertEquals(State.SAVE, new WifiJoin(w, "Student-5G", "ABC1", "pw", false, 0).next(0));
    }
    @Test public void anExistingConnectionReportedLateIsNotTheNewOne() {
        w.canSave = true; w.allowed = false; w.saved.add(4); w.connected = "Student-5G";
        w.network = false; w.connections = 0; // Android tells the app about the live connection only after a moment
        WifiJoin j = new WifiJoin(w, "Student-5G", "ABC1", "pw", false, 0);
        assertEquals(State.WORKING, j.next(0));
        w.network = true; w.connections = 1;
        assertEquals(State.SAVE, j.next(250));
        j.answered(true, 3000);
        assertEquals("still the account before", State.WORKING, j.next(4000));
    }
}
