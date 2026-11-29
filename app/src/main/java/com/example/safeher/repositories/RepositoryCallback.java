package com.example.safeher.repositories;

/**
 * Generic asynchronous callback used by SafeHer repositories across Firebase and Local Demo Mode.
 *
 * @param <T> Result payload type.
 */
public interface RepositoryCallback<T> {
    void onSuccess(T result);

    void onError(String errorMessage);
}
