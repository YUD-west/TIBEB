package com.tibeb.service;

import com.tibeb.domain.ValidationException;
import com.tibeb.persistence.BackupManager;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Admin-enforced service wrapper over WAL-safe BackupManager integrating post-restore
 * administrator session revalidation (#10).
 */
public class BackupService {

    private final BackupManager backupManager;
    private final AuthService authService;

    public BackupService(BackupManager backupManager, AuthService authService) {
        this.backupManager = Objects.requireNonNull(backupManager, "backupManager");
        this.authService = Objects.requireNonNull(authService, "authService");
    }

    public Path createBackup(Path targetBackupFile) {
        authService.requireAuthenticatedAdmin();
        if (targetBackupFile == null) {
            throw new ValidationException("Backup target file is required.");
        }
        return backupManager.createBackup(targetBackupFile);
    }

    /**
     * Requires authenticated admin before restoration begins. On restore failure, preserves both
     * the existing database (via BackupManager) and the current admin session. On success,
     * revalidates the session against the newly restored database (clearing to Visitor Mode if
     * missing, username-mismatched, or deactivated).
     */
    public void restoreBackup(Path candidateBackupFile) {
        authService.requireAuthenticatedAdmin();
        if (candidateBackupFile == null) {
            throw new ValidationException("Candidate backup file is required.");
        }
        backupManager.restoreBackup(candidateBackupFile);
        authService.revalidateCurrentSessionAfterRestore();
    }
}
