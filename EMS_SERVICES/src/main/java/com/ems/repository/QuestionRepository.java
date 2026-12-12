package com.ems.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ems.entity.Question;
import com.ems.enums.CertificationLevel;
import com.ems.enums.QuestionSeverity;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    Optional<Question> findByQuestionCodeIgnoreCase(String questionCode);

    boolean existsByQuestionCodeIgnoreCase(String questionCode);

    List<Question> findByCertificationLevelAndActiveTrue(CertificationLevel certificationLevel);

    /** Real-exam pool: active questions of the given severities, demo questions excluded. */
    List<Question> findByCertificationLevelAndSeverityInAndActiveTrueAndDemoFalse(
            CertificationLevel certificationLevel,
            java.util.Collection<QuestionSeverity> severities);

    /** Real-exam pool size for one severity, demo questions excluded. */
    long countByCertificationLevelAndSeverityAndActiveTrueAndDemoFalse(
            CertificationLevel certificationLevel,
            QuestionSeverity severity);

    /** The demo pool for a level. */
    List<Question> findByCertificationLevelAndDemoTrueAndActiveTrue(CertificationLevel certificationLevel);

    long countByCertificationLevelAndDemoTrueAndActiveTrue(CertificationLevel certificationLevel);

    @Query("""
            select q from Question q
            where (:questionCode is null or lower(q.questionCode) like :questionCode)
            and (:certificationLevel is null or q.certificationLevel = :certificationLevel)
            and (:severity is null or q.severity = :severity)
            and (:active is null or q.active = :active)
            and (:demo is null or q.demo = :demo)
            and (:searchText is null or lower(q.questionText) like :searchText)
            order by q.questionCode asc
            """)
    List<Question> search(
            @Param("questionCode") String questionCode,
            @Param("certificationLevel") CertificationLevel certificationLevel,
            @Param("severity") QuestionSeverity severity,
            @Param("active") Boolean active,
            @Param("demo") Boolean demo,
            @Param("searchText") String searchText);
}
