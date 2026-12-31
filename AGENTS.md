# AGENTS.md

## Property tests

Property tests use lynx, live beside the unit tests in `src/test`, and are named `*PropertyTest`. `gradle.properties` sets the seed to 1, so do not pass a `seed` argument: the property would override it. Use the default iterations and steps unless there is a clear reason not to, since the nightly run checks many more inputs.

Only write one where generated inputs can find something examples can't: a large space of inputs or operation sequences, such as round trips, parsers, caches, concurrency helpers, and stateful structures. Do not write one for behavior the unit tests already cover, for simple field mappings, or for guards and state tables that a few examples can list in full.

Do not stub a mock in each iteration: a stubbed mock is never freed, so the nightly run runs out of memory. Use a fake, or create each stubbed mock once and reuse it. Create mocks with `stubOnly = true`.

The reader must be able to confirm the check is correct, so keep them very clean:
- The test name is the invariant: a backtick string stating what must always be true. Test one invariant per test
- Make the generated states and the invariant easy to see, using named generators and checks instead of long chains of conditions
- The test name states the invariant, so do not repeat it in a comment. Only comment a test for what the name cannot say, such as a tolerance, an unchecked case or a known bug
- Comment them well. Say on the class what is under test and what is generated, and on generators and checks what they produce, including any bias, tolerance, or excluded input and the reason for it.

When one fails, decide whether the library or the test is wrong before changing either.

The nightly workflow (`.github/workflows/property-tests.yml`) runs the property tests with a random seed and many more iterations. To replay a failure, pass the reported seed and the same multiplier:

```shell
./gradlew test --rerun --tests '*PropertyTest' -Dlynx.seed=<seed> -Dlynx.iterations.multiplier=100
```
