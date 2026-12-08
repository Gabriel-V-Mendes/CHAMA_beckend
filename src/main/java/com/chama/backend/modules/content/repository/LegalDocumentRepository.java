package com.chama.backend.modules.content.repository;

import com.chama.backend.modules.content.model.LegalDocument;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repositório dos documentos legais versionados (Termos de Uso e Política de Privacidade). */
public interface LegalDocumentRepository extends JpaRepository<LegalDocument, UUID> {

	Optional<LegalDocument> findFirstByIsCurrentTrueOrderByPublishedAtDesc();
}
