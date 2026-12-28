package dev.azbito.razao.fiscal.internal;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.springframework.data.domain.Persistable;
import org.springframework.data.jpa.repository.JpaRepository;

/** O XML original de um documento importado, byte a byte. */
@Entity
@Table(name = "document_xml")
class DocumentXml implements Persistable<UUID> {

    @Id
    @Column(name = "document_id")
    private UUID documentId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false, updatable = false)
    private byte[] xml;

    protected DocumentXml() {
    }

    DocumentXml(UUID documentId, UUID tenantId, byte[] xml) {
        this.documentId = documentId;
        this.tenantId = tenantId;
        this.xml = xml;
    }

    byte[] xml() {
        return xml;
    }

    @Override
    public UUID getId() {
        return documentId;
    }

    /** Só se grava uma vez: sem isto o Spring Data faria um SELECT antes de cada INSERT. */
    @Override
    public boolean isNew() {
        return true;
    }
}

interface DocumentXmlRepository extends JpaRepository<DocumentXml, UUID> {
}
