# M2 development incidents

## M2-01, December 2, 2026

- Baseline Maven compilation and test execution require access to a writable dependency cache.
- Running `mvn clean compile` reported `Could not create local repository at C:\.m2\repository`. Pointing Maven at the existing user cache reported `Could not open file channel` for an artifact lock. Disabling file locks reached javac, which reported `Fatal error compiling` and named the cached Windows JavaFX Controls JAR.
- The execution environment restricted use of both cache paths. The same cached artifacts worked from a writable workspace copy supplied via `-Dmaven.repo.local`.
- Baseline clean compile and test succeeded in offline mode. Surefire found zero tests. The M1 development smoke passed five scenarios and 48 rotations.
- The incident is resolved for this workspace. Repeat an offline clean build on restricted hosts using a writable cache. Plain Maven invocations still depend on the caller's cache configuration.

## M2-02, December 2, 2026

- After enabling FIFO, `java --class-path target/classes scripts/Milestone1Smoke.java` stopped with `AssertionError: preview is labeled` in `verifyTemporaryReturn`.
- The M1-only check expects every mode to display Coming Soon. `StackingMode.toString` now labels FIFO as live, as required for M2.
- The original smoke is retained for the M1 baseline. `scripts/LiveAlgorithmsSmoke.java` passed the FIFO examples and 60 rotations. Maven clean test found zero formal tests.
- For the live build, assert that only deferred choices display Coming Soon. The JavaFX smoke checks this distinction. The M1 assertion is an expected milestone behavior change.
