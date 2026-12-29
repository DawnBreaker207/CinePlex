package com.dawn.common.core.utils;

import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.exception.ApiException;
import org.springframework.http.HttpStatus;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Centralized generic state-transition validator (from Warehouse/Auction pattern).
 */
public final class StateMachineValidator {

    private final Map<String, Map<Enum<?>, Set<Enum<?>>>> machines = new ConcurrentHashMap<>();

    public <S extends Enum<S>> void allow(String machine, Class<S> type, S from, S to) {
        machines.computeIfAbsent(machine, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(from, k -> ConcurrentHashMap.newKeySet())
                .add(to);
    }

    @SafeVarargs
    public final <S extends Enum<S>> void allowAll(String machine, Class<S> type, S from, S... targets) {
        for (S target : targets) {
            allow(machine, type, from, target);
        }
    }

    public <S extends Enum<S>> boolean canTransition(String machine, S current, S next) {
        Map<Enum<?>, Set<Enum<?>>> rules = machines.get(machine);
        if (rules == null || current == null || next == null) {
            return false;
        }
        Set<Enum<?>> allowed = rules.get(current);
        return allowed != null && allowed.contains(next);
    }

    public <S extends Enum<S>> S validate(String machine, S current, S next) {
        if (!canTransition(machine, current, next)) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.INVALID_STATE_TRANSITION.format(current, next));
        }
        return next;
    }

    public static <S extends Enum<S>> Map<S, Set<S>> immutableGraph(Class<S> type, Map<S, Set<S>> transitions) {
        Map<S, Set<S>> copy = new EnumMap<>(type);
        transitions.forEach((k, v) -> copy.put(k, Set.copyOf(EnumSet.copyOf(v))));
        return Map.copyOf(copy);
    }
}
