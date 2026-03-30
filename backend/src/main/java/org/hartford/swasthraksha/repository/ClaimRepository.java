package org.hartford.swasthraksha.repository;

import org.hartford.swasthraksha.model.Claim;
import org.hartford.swasthraksha.model.PolicyAssignment;
import org.hartford.swasthraksha.model.Users;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ClaimRepository extends JpaRepository<Claim, Long> {
    List<Claim> findByClaimant(Users claimant);

    Claim findByClaimNumber(String claimNumber);

    List<Claim> findByReviewedBy(Users officer);

    List<Claim> findByClaimant_Id(Long userId);

    @Query("SELECT MAX(c.reviewDate) FROM Claim c WHERE c.policy = :policy and c.status = 'APPROVED'")
    Optional<LocalDate> findLatestClaimDateByPolicy(@Param("policy") PolicyAssignment policy);

    @Query("SELECT c FROM Claim c WHERE c.claimant.id = :userId AND c.createdAt >= :startDate ORDER BY c.createdAt DESC")
    List<Claim> findClaimsByUserSince(@Param("userId") Long userId, @Param("startDate") LocalDateTime startDate);

    @Query("SELECT COUNT(c) FROM Claim c WHERE c.claimant.id = :userId AND LOWER(c.hospitalName) = LOWER(:hospitalName)")
    long countClaimsByHospitalAndUser(@Param("userId") Long userId, @Param("hospitalName") String hospitalName);

    Claim findFirstByClaimant_IdOrderByCreatedAtDesc(Long userId);
}
