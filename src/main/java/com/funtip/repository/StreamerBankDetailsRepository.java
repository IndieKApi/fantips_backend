// StreamerBankDetailsRepository.java
package com.funtip.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.funtip.entity.StreamerBankDetails;

@Repository
public interface StreamerBankDetailsRepository
        extends JpaRepository<StreamerBankDetails, Long> {

    Optional<StreamerBankDetails> findByStreamerId(Long streamerId);
    boolean existsByStreamerId(Long streamerId);
}