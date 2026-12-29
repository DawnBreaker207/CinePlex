package com.dawn.catalog.repository;

import com.dawn.catalog.model.Campaign;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface CampaignRepository extends JpaRepository<Campaign, Long> {
    List<Campaign> findAllByOrderByStartsAtDescIdDesc();

    List<Campaign> findByActiveTrueAndStartsAtLessThanEqualAndEndsAtGreaterThanEqualOrderByEndsAtAsc(
            Instant nowStart, Instant nowEnd);
}
