package com.dto.request;

// accountId null turns the move back into an ordinary transaction. rememberForPayee (null means
// yes) saves a payee rule so the payee's future payments are moves to that account too.
public record SetTransferAccountRequest(Integer accountId, Boolean rememberForPayee) {

    public boolean remembersPayee() {
        return rememberForPayee == null || rememberForPayee;
    }
}
