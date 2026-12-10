package com.fintech.platform.service;

import java.beans.Transient;
import java.math.BigDecimal;

import org.springframework.stereotype.Service;
import com.fintech.platform.repository.*;

import jakarta.transaction.Transactional;

@Service
public class TransferService {

    private final AccountRepository accounts;

    private final TransferJournal journal;

    public TransferService(
            AccountRepository accounts,
            TransferJournal journal) {

        this.accounts = accounts;
        this.journal = journal;
    }
    @Transactional
    public long transfer(long sourceId,long destinationId,BigDecimal amount){
        journal.record(sourceId, destinationId, amount);
        return journal.record(sourceId, destinationId, amount);
    }
}