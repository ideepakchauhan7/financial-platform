package com.fintech.platform.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fintech.platform.dto.FinancialDtos.AccountDetailsResponse;
import com.fintech.platform.dto.FinancialDtos.AccountResponse;
import com.fintech.platform.dto.FinancialDtos.CreateAccountRequest;
import com.fintech.platform.dto.FinancialDtos.CreateCustomerRequest;
import com.fintech.platform.dto.FinancialDtos.CustomerResponse;
import com.fintech.platform.entity.Account;
import com.fintech.platform.entity.Customer;
import com.fintech.platform.exception.ResourceNotFoundException;
import com.fintech.platform.repository.AccountRepository;
import com.fintech.platform.repository.CustomerRepository;

@Service
public class AccountService {
    private final CustomerRepository customers;
    private final AccountRepository accounts;

    public AccountService(CustomerRepository customers, AccountRepository accounts) {

        this.customers = customers;
        this.accounts = accounts;
    }

    @Transactional
    public CustomerResponse registerCustomer(CreateCustomerRequest request) {
        Customer customer = new Customer(request.name(), request.email());

        Customer saved = customers.save(customer);
        return toCustomerResponse(saved);
    }

    @Transactional(readOnly = true)
    public CustomerResponse getCustomer(long id) {
        Customer customer = customers.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer Not Found"));
        return toCustomerResponse(customer);
    }

    @Transactional
    public AccountResponse openAccount(CreateAccountRequest request) {
        Customer customer = customers.findById(request.customerId())
                .orElseThrow(() -> new ResourceNotFoundException("Customer Not Found"));
        Account account = new Account(customer);
        Account saved = accounts.save(account);
        return toAccountResponse(saved);
    }

    @Transactional(readOnly = true)
    public AccountResponse getAccount(long id) {
        Account account = accounts.findById(id).orElseThrow(() -> new ResourceNotFoundException("Account Not Found"));
        return toAccountResponse(account);
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> getCustomerAccounts(
            long customerId) {

        if (!customers.existsById(customerId)) {

            throw new ResourceNotFoundException(
                    "Customer not found");
        }

        return accounts
                .findTop50ByCustomerIdOrderByIdAsc(customerId)
                .stream()
                .map(this::toAccountResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public AccountDetailsResponse getAccountDetails(long id) {

        Account account = accounts.findDetailedAccount(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Account not found"));

        return new AccountDetailsResponse(
                account.getId(),
                account.getCustomerId(),
                account.getCustomer().getName(),
                account.getCurrency(),
                account.getBalance(),
                account.getStatus().name());
    }

    private CustomerResponse toCustomerResponse(Customer customer) {
        return new CustomerResponse(customer.getId(), customer.getName(), customer.getEmail(), customer.getCreatedAt());
    }

    private AccountResponse toAccountResponse(Account account) {
        return new AccountResponse(account.getId(), account.getCustomerId(), account.getCurrency(),
                account.getBalance(), account.getStatus().name(), account.getCreatedAt());
    }

}