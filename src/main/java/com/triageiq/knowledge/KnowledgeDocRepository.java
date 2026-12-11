package com.triageiq.knowledge;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KnowledgeDocRepository extends JpaRepository<KnowledgeDoc, UUID> {
    List<KnowledgeDoc> findAllByActiveTrue();
    List<KnowledgeDoc> findAllByActiveTrueAndIndexedFalse();
}
