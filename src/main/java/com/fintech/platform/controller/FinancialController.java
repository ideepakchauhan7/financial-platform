
package com.fintech.platform.controller;

import com.fintech.platform.dto.FinancialDtos.*;
import com.fintech.platform.service.AccountService;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;

import org.springframework.security.access.prepost
    .PreAuthorize;

import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api")
@PreAuthorize("denyAll()")
public class FinancialController {

    private final AccountService service;

    public FinancialController(AccountService service) {
        this.service = service;
    }


    // Administrative customer creation
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/customers")
    public ResponseEntity<CustomerResponse> createCustomer(
            @Valid @RequestBody
            CreateCustomerRequest request) {

        var created = service.registerCustomer(request);

        return ResponseEntity.created(
            URI.create("/api/customers/" + created.id())
        ).body(created);
    }


    // Retrieve an authorized customer
    @PreAuthorize("""
        hasRole('ADMIN') or
        (hasRole('CUSTOMER') and
         @financialAccess.ownsCustomer(authentication, #p0))
        """)
    @GetMapping("/customers/{id}")
    public CustomerResponse getCustomer(
            @PathVariable("id") long id) {

        return service.getCustomer(id);
    }


    // Open an account only for an authorized customer
    @PreAuthorize("""
        hasRole('ADMIN') or
        (hasRole('CUSTOMER') and
         @financialAccess.ownsCustomer(
             authentication, #p0.customerId()))
        """)
    @PostMapping("/accounts")
    public ResponseEntity<AccountResponse> createAccount(
            @Valid @RequestBody
            CreateAccountRequest request) {

        var created = service.openAccount(request);

        return ResponseEntity.created(
            URI.create("/api/accounts/" + created.id())
        ).body(created);
    }


    // Retrieve an authorized account
    @PreAuthorize("""
        hasRole('ADMIN') or
        (hasRole('CUSTOMER') and
         @financialAccess.ownsAccount(authentication, #p0))
        """)
    @GetMapping("/accounts/{id}")
    public AccountResponse getAccount(
            @PathVariable("id") long id) {

        return service.getAccount(id);
    }


    // Retrieve detailed account information
    @PreAuthorize("""
        hasRole('ADMIN') or
        (hasRole('CUSTOMER') and
         @financialAccess.ownsAccount(authentication, #p0))
        """)
    @GetMapping("/accounts/{id}/details")
    public AccountDetailsResponse getAccountDetails(
            @PathVariable("id") long id) {

        return service.getAccountDetails(id);
    }


    // Retrieve accounts belonging to an authorized customer
    @PreAuthorize("""
        hasRole('ADMIN') or
        (hasRole('CUSTOMER') and
         @financialAccess.ownsCustomer(authentication, #p0))
        """)
    @GetMapping("/customers/{id}/accounts")
    public List<AccountResponse> getCustomerAccounts(
            @PathVariable("id") long id) {

        return service.getCustomerAccounts(id);
    }
}
