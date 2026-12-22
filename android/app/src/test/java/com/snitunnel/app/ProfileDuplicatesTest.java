package com.snitunnel.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class ProfileDuplicatesTest {
    private static Profile profile(String name, String address, String localId) throws Exception {
        return new Profile(new JSONObject()
                .put("ps", name).put("add", address).put("port", 443)
                .put("id", "00000000-0000-4000-8000-000000000104")
                .put("net", "ws").put("tls", "tls").put("sni", "ea.com")
                .put("host", "ws.example").put("path", "/socket")
                .put("localId", localId));
    }

    @Test public void sameServerIgnoresNameAndLocalId() throws Exception {
        assertTrue(ProfileDuplicates.same(profile("A", "server.example", "one"), profile("B", "server.example", "two")));
    }

    @Test public void differentAddressIsNotADuplicate() throws Exception {
        assertFalse(ProfileDuplicates.same(profile("A", "server.example", "one"), profile("A", "other.example", "one")));
    }

    @Test public void blankNameFallsBackToTheAddress() throws Exception {
        assertEquals("server.example", profile("", "server.example", "x").name());
        assertEquals("Named", profile("Named", "server.example", "x").name());
    }

    @Test public void sharedLocalIdsAreMadeUniqueKeepingTheFirst() throws Exception {
        Profile first = profile("A", "server.example", "shared");
        Profile second = profile("B", "server.example", "shared");
        List<Profile> input = Arrays.asList(first, second);
        assertTrue(ProfileDuplicates.ensureUniqueIds(input));
        assertEquals("shared", first.id());
        assertFalse(first.id().equals(second.id()));
        assertFalse(ProfileDuplicates.ensureUniqueIds(input)); // already unique
    }

    @Test public void uniqueKeepsFirstOccurrenceOrder() throws Exception {
        List<Profile> input = Arrays.asList(
                profile("first", "server.example", "1"),
                profile("second", "server.example", "2"),
                profile("third", "other.example", "3"));
        List<Profile> unique = ProfileDuplicates.unique(input);
        assertEquals(2, unique.size());
        assertEquals("first", unique.get(0).name());
        assertEquals("third", unique.get(1).name());
    }
}
