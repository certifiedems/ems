package com.ems.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ems.entity.CertificationFeePolicy;
import com.ems.enums.CertificationLevel;

public interface CertificationFeePolicyRepository extends JpaRepository<CertificationFeePolicy, Long> {

    Optional<CertificationFeePolicy> findByCertificationLevel(CertificationLevel certificationLevel);
}
