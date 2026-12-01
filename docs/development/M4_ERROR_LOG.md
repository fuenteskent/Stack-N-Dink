# M4 development incidents

## M4-01, December 2, 2026

- The final Maven packaging step for all live modes requires Maven 3.10.0's default JAR plugin.
- Running `mvn -o "-Dmaven.repo.local=$PWD/.cache/maven" clean verify` should build the application JAR. It initially reported `Plugin org.apache.maven.plugins:maven-jar-plugin:3.5.1 or one of its dependencies could not be resolved`. The copied cache lacked that plugin. An ordinary online retry reported `Permission denied: getsockopt`.
- An approved Maven Central run populated the workspace cache. A subsequent offline `clean verify` completed and produced `target/stack-n-dink-0.1.0-SNAPSHOT.jar` without editing the POM.
- The incident is resolved. QA can repeat offline verify with a cache containing all default lifecycle plugins for the current Maven version. Fresh caches require access to the required dependencies.
