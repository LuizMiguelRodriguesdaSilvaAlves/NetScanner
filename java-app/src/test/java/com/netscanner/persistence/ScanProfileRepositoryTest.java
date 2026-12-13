package com.netscanner.persistence;

import com.netscanner.model.ScanProfile;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Regression tests for scan-profile validation and SQLite CRUD behavior. */
class ScanProfileRepositoryTest {
    @TempDir
    Path temporaryDirectory;

    private ScanProfileRepository newRepository() throws Exception {
        return new ScanProfileRepository(temporaryDirectory.resolve("netscanner.db"));
    }

    @Test
    void createsAndListsBothSupportedProfileTypes() throws Exception {
        ScanProfileRepository repository = newRepository();

        ScanProfile discovery = repository.createProfile(
                "Local discovery", "HOST_DISCOVERY", "127.0.0.1/32", null, 500, 64
        );
        ScanProfile portScan = repository.createProfile(
                "Web ports", "TCP_PORT_SCAN", "127.0.0.1", "80,443,8080", 750, 32
        );

        List<ScanProfile> profiles = repository.findAll();
        assertEquals(2, profiles.size());
        assertTrue(profiles.stream().anyMatch(profile -> profile.id() == discovery.id()));
        assertTrue(profiles.stream().anyMatch(profile -> profile.id() == portScan.id()));
        assertTrue(discovery.isHostDiscovery());
        assertEquals("Web ports", portScan.name());
        assertEquals("80,443,8080", portScan.ports());
    }

    @Test
    void updatesAProfileWithoutChangingItsIdentity() throws Exception {
        ScanProfileRepository repository = newRepository();
        ScanProfile original = repository.createProfile(
                "Initial", "HOST_DISCOVERY", "127.0.0.1/32", null, 500, 64
        );

        ScanProfile updated = repository.updateProfile(
                original.id(), "Updated", "TCP_PORT_SCAN", "127.0.0.1", "22,443", 1000, 16
        );

        assertEquals(original.id(), updated.id());
        assertEquals("Updated", updated.name());
        assertEquals("TCP_PORT_SCAN", updated.scanType());
        assertEquals("22,443", updated.ports());
        assertEquals(1000, updated.timeoutMs());
        assertEquals(16, updated.maxWorkers());
    }

    @Test
    void deletesOnlyTheSelectedProfile() throws Exception {
        ScanProfileRepository repository = newRepository();
        ScanProfile first = repository.createProfile(
                "Keep", "HOST_DISCOVERY", "127.0.0.1/32", null, 500, 64
        );
        ScanProfile second = repository.createProfile(
                "Remove", "TCP_PORT_SCAN", "127.0.0.1", "80", 500, 64
        );

        repository.deleteProfile(second.id());

        List<ScanProfile> remaining = repository.findAll();
        assertEquals(1, remaining.size());
        assertEquals(first.id(), remaining.get(0).id());
        assertThrows(IllegalArgumentException.class, () -> repository.deleteProfile(second.id()));
    }

    @Test
    void profileNamesAreUniqueIgnoringCase() throws Exception {
        ScanProfileRepository repository = newRepository();
        repository.createProfile("Office", "HOST_DISCOVERY", "127.0.0.1/32", null, 500, 64);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> repository.createProfile(
                        "office", "HOST_DISCOVERY", "127.0.0.1/32", null, 500, 64
                )
        );

        assertTrue(exception.getMessage().contains("already exists"));
    }

    @Test
    void rejectsInvalidProfileParameters() throws Exception {
        ScanProfileRepository repository = newRepository();

        assertThrows(IllegalArgumentException.class,
                () -> repository.createProfile(" ", "HOST_DISCOVERY", "127.0.0.1/32", null, 500, 64));
        assertThrows(IllegalArgumentException.class,
                () -> repository.createProfile("No target", "HOST_DISCOVERY", " ", null, 500, 64));
        assertThrows(IllegalArgumentException.class,
                () -> repository.createProfile("No ports", "TCP_PORT_SCAN", "127.0.0.1", " ", 500, 64));
        assertThrows(IllegalArgumentException.class,
                () -> repository.createProfile("Bad timeout", "HOST_DISCOVERY", "127.0.0.1/32", null, 99, 64));
        assertThrows(IllegalArgumentException.class,
                () -> repository.createProfile("Bad workers", "HOST_DISCOVERY", "127.0.0.1/32", null, 500, 129));
        assertThrows(IllegalArgumentException.class,
                () -> repository.createProfile("Unknown", "UDP_SCAN", "127.0.0.1", "53", 500, 64));
    }
}
