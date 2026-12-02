package com.example.wallet.domain;

import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Transient;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/**
 * Base for insert-only rows whose UUID is assigned by the application. Without {@link Persistable}
 * Spring Data cannot tell such an entity is new and would {@code merge} it (an extra SELECT, and
 * a silent overwrite if the id ever collided); with it, {@code save} is a plain INSERT.
 */
@MappedSuperclass
public abstract class AppendOnlyEntity implements Persistable<UUID> {

    @Id
    private UUID id;

    @Transient
    private boolean newEntity = true;

    protected AppendOnlyEntity() {
        // required by JPA
    }

    protected AppendOnlyEntity(UUID id) {
        this.id = id;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return newEntity;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.newEntity = false;
    }
}
