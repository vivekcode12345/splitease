# SplitEase Core Java v1 (Legacy)

This is the original Core Java, JDBC, and `HttpServer` implementation. The active application is v2 in the repository's `backend/` and `frontend/` directories.

## Compile

From this directory, with a JDK and MySQL Connector/J in `lib/`:

```sh
mkdir -p bin
javac -cp "lib/*" -d bin $(find src -name '*.java')
```

Initialize the legacy schema with `mysql -u root -p < database/schema.sql`. Configure `DB_PASSWORD` for the database connection, then launch with:

```sh
java -cp "bin:lib/*" com.splitease.web.MainServer
```
