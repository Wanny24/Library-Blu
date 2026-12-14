package elibrary.view;

import elibrary.model.Library.Account;

public record ViewContext(Account user, String csrfToken, Notice notice) {
    public record Notice(String message, boolean error) {}
}
