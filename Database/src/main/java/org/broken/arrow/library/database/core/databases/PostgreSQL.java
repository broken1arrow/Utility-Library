package org.broken.arrow.library.database.core.databases;

import org.broken.arrow.library.database.builders.ConnectionSettings;
import org.broken.arrow.library.database.connection.HikariCP;
import org.broken.arrow.library.database.core.SQLDatabaseQuery;
import org.broken.arrow.library.database.utility.DatabaseCommandConfig;
import org.broken.arrow.library.logging.Logging;
import org.broken.arrow.library.logging.Validate;

import javax.annotation.Nonnull;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLRecoverableException;

/**
 * Represents a PostgreSQL database connection handler, supporting both direct JDBC connections
 * and HikariCP connection pooling if available.
 * <p>
 * This class extends {@link SQLDatabaseQuery} to provide PostgreSQL-specific connection
 * handling, including automatic database creation and connection management.
 */
public class PostgreSQL extends SQLDatabaseQuery {

    private final Logging log = new Logging(PostgreSQL.class);
    private final ConnectionSettings preferences;
    private final boolean isHikariAvailable;
    private final String startSQLUrl;
    private final String driver;
    private HikariCP hikari;
    private boolean hasCastException;
    private boolean databaseExists;

    /**
     * Creates a new PostgreSQL instance with the given connection preferences.
     * This constructor will check and create the database if needed.
     *
     * @param preferences The preferences for connecting to the database.
     */
    public PostgreSQL(final ConnectionSettings preferences) {
        this(preferences, true, "com.zaxxer.hikari.HikariConfig");
    }

    /**
     * Creates a new PostgreSQL instance with the given connection preferences.
     *
     * @param preferences    The set preference information to connect to the database.
     * @param createDatabase If it shall check and create the database if it not created yet.
     */
    public PostgreSQL(@Nonnull ConnectionSettings preferences, boolean createDatabase) {
        this(preferences, createDatabase, "com.zaxxer.hikari.HikariConfig");
    }

    /**
     * Creates a new PostgreSQL instance with the given connection preferences.
     * <p>
     * <strong>This below is the suggested drivers, but they don't work.</strong>
     * <ul>
     * <li>"com.impossibl.postgres.jdbc.PGDataSource";</li>
     * <li>"org.postgresql.ds.PGConnectionPoolDataSource";</li>
     * <li>"org.postgresql.xa.PGXADataSource";</li>
     * <li>"org.postgresql.ds.PGSimpleDataSource";</li>
     * </ul>
     * <p>
     * <strong>The working driver is: "org.postgresql.Driver"</strong>
     *
     * @param preferences    The set preference information to connect to the database.
     * @param hikariClazz    If you shade the lib to your plugin, so for this api shall find it you need to set the path.
     * @param createDatabase If it shall check and create the database if it is not created yet.
     */
    public PostgreSQL(@Nonnull ConnectionSettings preferences, boolean createDatabase, String hikariClazz) {
        super(preferences);
        this.preferences = preferences;
        this.isHikariAvailable = isDriverFound(hikariClazz);
        this.startSQLUrl = "jdbc:postgresql://";

        this.loadDriver("org.postgresql.Driver");
        this.driver = "org.postgresql.Driver";
        if (createDatabase)
            createMissingDatabase();
    }

    @Override
    public Connection connect() {
        Validate.checkNotNull(preferences, "You need to set preferences for the database");
        Connection connection = null;
        try {
            if (!hasCastException) {
                connection = this.setupConnection();
            }
            hasCastException = false;
        } catch (SQLRecoverableException exception) {
            hasCastException = true;
            log.log(exception, () -> "Unable to connect to the database. Please try this action again after re-establishing the " +
                    "connection. This issue might be caused by a temporary connectivity problem or a timeout.");

        } catch (SQLException throwable) {
            hasCastException = true;
            log.log(throwable, () -> "Could not connect to the database. Check the error message and make sure the database is running.");
        }
        return connection;
    }

    @Nonnull
    @Override
    public DatabaseCommandConfig databaseConfig() {
        return new DatabaseCommandConfig(ResultSet.TYPE_SCROLL_SENSITIVE, ResultSet.CONCUR_UPDATABLE, (queryBuildContext) -> {
            queryBuildContext.onUpdate((sqlHandler, columnsData, whereClause) -> {
                if (whereClause != null)
                    return sqlHandler.updateTable(updateBuilder -> updateBuilder.putAll(columnsData), whereClause);
                return sqlHandler.insertIntoTable(updateBuilder -> updateBuilder.addAll(columnsData));
            });
            queryBuildContext.onInsert((sqlHandler, columnsData) -> sqlHandler.insertIntoTable(updateBuilder ->
                    updateBuilder.addAll(columnsData))
            );
        });
    }

    @Override
    public boolean hasConnectionFailed() {
        return hasCastException;
    }

    @Override
    protected void resetConnectionFailed() {
        hasCastException = false;
    }

    /**
     * Sets up and returns a new connection to the PostgreSQL database.
     * <p>
     * Uses HikariCP if available; otherwise, establishes a direct JDBC connection.
     *
     * @return a new {@link Connection} instance.
     * @throws SQLException if the connection setup fails.
     */
    public Connection setupConnection() throws SQLException {
        Connection connection;

        if (isHikariAvailable) {
            if (this.hikari == null)
                this.hikari = new HikariCP(this, this.driver);
            connection = this.hikari.getConnection(startSQLUrl);
        } else {
            String databaseName = preferences.getDatabaseName();
            String hostAddress = preferences.getHostAddress();
            String port = preferences.getPort();
            String user = preferences.getUser();
            String password = preferences.getPassword();
            String extra = preferences.getQuery();
            if (extra.isEmpty())
                extra = "?useSSL=false&useUnicode=yes&characterEncoding=UTF-8&autoReconnect=" + true;
            connection = DriverManager.getConnection(startSQLUrl + hostAddress + ":" + port + "/" + databaseName + extra, user, password);
        }

        return connection;
    }

    /**
     * Checks if the database specified in the connection settings exists, and creates it if missing.
     * <p>
     * This method establishes a connection to the PostgreSQL server without selecting a database,
     * then attempts to create the database if it does not already exist.
     */
    private void createMissingDatabase() {
        String databaseName = preferences.getDatabaseName();
        String hostAddress = preferences.getHostAddress();
        String port = preferences.getPort();
        String user = preferences.getUser();
        String password = preferences.getPassword();

        try (Connection createDatabase = DriverManager.getConnection(startSQLUrl + hostAddress + ":" + port + "/?useSSL=false&useUnicode=yes&characterEncoding=UTF-8", user, password);) {
            try (PreparedStatement checkStatement = createDatabase.prepareStatement("SELECT 1 FROM pg_database WHERE datname = ?")) {
                checkStatement.setString(1, databaseName);
                try (ResultSet resultSet = checkStatement.executeQuery()) {
                    databaseExists = resultSet.next();
                }
            }
            // If the database doesn't exist, create it
            if (!databaseExists) {
                try (PreparedStatement createStatement = createDatabase.prepareStatement("CREATE DATABASE " + databaseName)) {
                    createStatement.executeUpdate();
                }
            }
        } catch (SQLException e) {
            log.log(e, () -> "Failed to connect to the database with the database name: " + databaseName);
        }
    }

    @Override
    public boolean usingHikari() {
        return this.isHikariAvailable;
    }
}
