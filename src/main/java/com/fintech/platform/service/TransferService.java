package com.fintech.platform.service;

import org.springframework.stereotype.Service;
import com.fintech.platform.repository.*;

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
}