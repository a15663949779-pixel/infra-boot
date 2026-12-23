package com.example.framework.file;

import com.example.framework.file.client.impl.DefaultRemoteStorageClient;
import com.example.framework.file.config.FileProperties;
import com.example.framework.file.manager.FileStorageManager;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RemoteStorageConfigurationTest {
    @Test void enabledPlaceholderRemoteStorageIsRejectedBeforeAnyFileOperation() {
        var properties = new FileProperties(); properties.getRemote().setEnabled(true);
        assertThrows(IllegalStateException.class, () -> new FileStorageManager(properties, new DefaultRemoteStorageClient()));
    }
    @Test void localOnlyModeStillStarts() {
        assertDoesNotThrow(() -> new FileStorageManager(new FileProperties(), new DefaultRemoteStorageClient()));
    }
}
