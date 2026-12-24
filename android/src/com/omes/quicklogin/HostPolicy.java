package com.omes.quicklogin;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Decides where saved details may be typed without asking first. */
final class HostPolicy {
    private static final Set<String> KNOWN = new HashSet<String>(Arrays.asList(
            "https://cas.xmu.edu.my", "https://acad.xmu.edu.my"));
    private final Set<String> trusted;

    /** @param trusted addresses the person has allowed; read live, so later additions count */
    HostPolicy(Set<String> trusted) {
        this.trusted = trusted;
    }

    boolean allowed(String origin) {
        return KNOWN.contains(origin) || trusted.contains(origin);
    }
}
