package edu.marketplace.dao;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Common generic contract for repository types that support lookup and listing. */
public interface ReadRepository<T, ID> {
    Optional<T> findById(ID id) throws SQLException;
    List<T> findAll() throws SQLException;
}
