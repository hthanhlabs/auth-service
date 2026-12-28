package com.thanhnguyen.authservice.exception;

//Tách riêng các exception nghiệp vụ để GlobalExceptionHandler ở bước 3
//map sang HTTP status chuẩn (400, 401, 409, 423)

public class AuthExceptions {
    public AuthExceptions() {

    }

    public static class DuplicateAccountException extends RuntimeException {
        public DuplicateAccountException(String message) {
            super(message);
        }
    }

    public static class InvalidCredentialsException extends RuntimeException {
        public InvalidCredentialsException(String message) {
            super(message);
        }
    }

    public static class InvalidTokenException extends RuntimeException {
        public InvalidTokenException(String message) {
            super(message);
        }
    }

    public static class TokenReuseDetectedException extends InvalidTokenException {
        public TokenReuseDetectedException(String message) {
            super(message);
        }
    }

    public static class InvalidRoleOperationException extends RuntimeException {
        public InvalidRoleOperationException(String message) {
            super(message);
        }
    }


    public static class AccountNotActiveException extends RuntimeException {
        public AccountNotActiveException(String message) {
            super(message);
        }
    }

    public static class ResourceNotFoundException extends RuntimeException {
        public ResourceNotFoundException(String message) {
            super(message);
        }
    }
}
