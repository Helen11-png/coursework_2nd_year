package com.mailforge.backend.template;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TemplateVersionRepository extends JpaRepository<TemplateVersion, Long> {

    List<TemplateVersion> findByTemplateIdOrderByVersionNoDesc(Long templateId);

    Optional<TemplateVersion> findByTemplateIdAndVersionNo(Long templateId, int versionNo);
}