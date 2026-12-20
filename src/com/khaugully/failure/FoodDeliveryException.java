package com.khaugully.failure;

/**
 * Root of the failure taxonomy. Sealed: every failure the program can raise is listed here,
 * so a caller (or a switch) can handle them exhaustively.
 *
 * <ul>
 *   <li>{@link InvalidInputException}  - caller error; expected, recoverable, shown to the user</li>
 *   <li>{@link NotFoundException}      - a referenced entity does not exist</li>
 *   <li>{@link IllegalTransitionException} - the order state machine refused a move</li>
 *   <li>{@link StorageException}       - infrastructure failure (file missing/corrupt)</li>
 * </ul>
 */
public sealed class FoodDeliveryException extends RuntimeException
        permits InvalidInputException, NotFoundException, IllegalTransitionException, StorageException {
    private static final long serialVersionUID = 1L;


    protected FoodDeliveryException(String message) { super(message); }
    protected FoodDeliveryException(String message, Throwable cause) { super(message, cause); }
}
