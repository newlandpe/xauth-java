package com.chernegasergiy.xauth.common.session;

import com.chernegasergiy.xauth.common.config.ConfigSource;
import com.chernegasergiy.xauth.common.form.XAuthForm;
import com.chernegasergiy.xauth.common.platform.Platform;
import com.chernegasergiy.xauth.common.platform.PlatformPlayer;
import com.chernegasergiy.xauth.common.platform.TaskHandle;
import com.chernegasergiy.xauth.common.platform.XAuthEventBus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.logging.Level;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

final class SessionTokenStoreTest {

    private static final Set<PosixFilePermission> OWNER_ONLY = EnumSet.of(
            PosixFilePermission.OWNER_READ,
            PosixFilePermission.OWNER_WRITE
    );

    @TempDir
    Path tempDir;

    @Test
    void persistsTokensWithOwnerOnlyPermissionsAndReloads() throws Exception {
        Path file = tempDir.resolve("sessions.json");
        Platform platform = stubPlatform(tempDir);

        SessionTokenStore store = new SessionTokenStore(file, platform);
        store.set("Steve", "jwt-token-123");

        if (supportsPosix(tempDir)) {
            assertEquals(OWNER_ONLY, Files.getPosixFilePermissions(file));
        }

        SessionTokenStore reloaded = new SessionTokenStore(file, platform);
        assertEquals("jwt-token-123", reloaded.get("steve"));
    }

    @Test
    void tightensExistingWorldReadableFileOnLoad() throws Exception {
        assumeTrue(supportsPosix(tempDir), "POSIX file permissions are not supported");

        Path file = tempDir.resolve("sessions.json");
        Files.writeString(file, "{\"alex\":\"tok\"}");
        Files.setPosixFilePermissions(file, EnumSet.of(
                PosixFilePermission.OWNER_READ,
                PosixFilePermission.OWNER_WRITE,
                PosixFilePermission.GROUP_READ,
                PosixFilePermission.OTHERS_READ
        ));

        SessionTokenStore store = new SessionTokenStore(file, stubPlatform(tempDir));
        assertEquals("tok", store.get("Alex"));
        assertEquals(OWNER_ONLY, Files.getPosixFilePermissions(file));
    }

    private static boolean supportsPosix(Path path) throws Exception {
        return Files.getFileStore(path).supportsFileAttributeView(PosixFileAttributeView.class);
    }

    private static Platform stubPlatform(Path dataFolder) {
        return new Platform() {
            @Override
            public void log(Level level, String message) {}

            @Override
            public Executor mainThread() {
                return Runnable::run;
            }

            @Override
            public TaskHandle runLater(Runnable task, long delaySeconds) {
                return () -> {};
            }

            @Override
            public PlatformPlayer getPlayerExact(String name) {
                return null;
            }

            @Override
            public Collection<? extends PlatformPlayer> getOnlinePlayers() {
                return List.of();
            }

            @Override
            public Path dataFolder() {
                return dataFolder;
            }

            @Override
            public ConfigSource reloadConfig() {
                return path -> null;
            }

            @Override
            public void protect(PlatformPlayer player) {}

            @Override
            public void restore(PlatformPlayer player) {}

            @Override
            public void refreshVisibility(PlatformPlayer player) {}

            @Override
            public void sendTitle(PlatformPlayer player, String title, String subtitle, int staySeconds) {}

            @Override
            public void clearTitle(PlatformPlayer player) {}

            @Override
            public boolean sendForm(PlatformPlayer player, XAuthForm form) {
                return false;
            }

            @Override
            public XAuthEventBus events() {
                return null;
            }
        };
    }
}
