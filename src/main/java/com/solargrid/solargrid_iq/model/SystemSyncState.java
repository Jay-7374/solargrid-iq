package com.solargrid.solargrid_iq.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "system_sync_state")
public class SystemSyncState {
    @Id
    private Long id = 1L;

    @Column(nullable = false)
    private LocalDateTime lastSyncCutoff;

    protected SystemSyncState() {
    }

    public SystemSyncState(LocalDateTime lastSyncCutoff) {
        this.id = 1L;
        this.lastSyncCutoff = lastSyncCutoff;
    }

    public Long getId() {
        return id;
    }

    public LocalDateTime getLastSyncCutoff() {
        return lastSyncCutoff;
    }

    public void setLastSyncCutoff(LocalDateTime lastSyncCutoff) {
        this.lastSyncCutoff = lastSyncCutoff;
    }
}
