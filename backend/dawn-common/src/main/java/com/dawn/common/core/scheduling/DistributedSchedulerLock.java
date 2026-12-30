package com.dawn.common.core.scheduling;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

@Component
@RequiredArgsConstructor
@Slf4j
public class DistributedSchedulerLock {

    private final JdbcTemplate jdbcTemplate;

    public boolean executeIfAcquired(String lockName, Runnable task) {
        Boolean executed = jdbcTemplate.execute((ConnectionCallback<Boolean>) connection -> {
            boolean acquired;
            try (PreparedStatement statement = connection.prepareStatement("SELECT GET_LOCK(?, 0)")) {
                statement.setString(1, lockName);
                try (ResultSet resultSet = statement.executeQuery()) {
                    if (!resultSet.next()) {
                        throw new SQLException("GET_LOCK returned no result for " + lockName);
                    }
                    int result = resultSet.getInt(1);
                    if (resultSet.wasNull()) {
                        throw new SQLException("GET_LOCK returned NULL for " + lockName);
                    }
                    acquired = result == 1;
                }
            }

            if (!acquired) {
                log.debug("Scheduler lock {} is held by another node", lockName);
                return false;
            }

            Throwable taskFailure = null;
            try {
                task.run();
                return true;
            } catch (RuntimeException | Error exception) {
                taskFailure = exception;
                throw exception;
            } finally {
                try (PreparedStatement statement = connection.prepareStatement("SELECT RELEASE_LOCK(?)")) {
                    statement.setString(1, lockName);
                    try (ResultSet resultSet = statement.executeQuery()) {
                        if (!resultSet.next() || resultSet.getInt(1) != 1 || resultSet.wasNull()) {
                            throw new SQLException("Could not release scheduler lock " + lockName);
                        }
                    }
                } catch (SQLException releaseFailure) {
                    if (taskFailure != null) {
                        taskFailure.addSuppressed(releaseFailure);
                    } else {
                        throw releaseFailure;
                    }
                }
            }
        });
        return Boolean.TRUE.equals(executed);
    }
}
