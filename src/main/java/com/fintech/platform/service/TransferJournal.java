package com.fintech.platform.service;

import com.fintech.platform.entity.Transfer;
import com.fintech.platform.repository.TransferRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
@Service
public class TransferJournal {
    private final TransferRepository transfers;

    public TransferJournal(TransferRepository transfers) {
        this.transfers = transfers;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public long record(long sourceId, long destinationId, BigDecimal amount) {
        Transfer transfer = new Transfer(sourceId, destinationId, amount);
        return transfers.save(transfer).getId();
    }
}
