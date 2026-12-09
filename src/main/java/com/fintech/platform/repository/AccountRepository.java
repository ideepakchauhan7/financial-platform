package com.fintech.platform.repository;

import com.fintech.platform.entity.Account;

import jakarta.persistence.LockModeType;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
public interface AccountRepository extends JpaRepository<Account,Long>{
    List<Account> findTop50ByCustomerIdOrderByIdAsc(Long customerId);
    @Query("""
        select a
        from Account a
        join fetch a.customer
        where a.id = :id
        """)
    Optional<Account> findDetailedAccount(
        @Param("id") Long id
    );


    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select a
        from Account a
        where a.id = :id
        """)
    Optional<Account> findByIdForUpdate(
        @Param("id") Long id
    );
}