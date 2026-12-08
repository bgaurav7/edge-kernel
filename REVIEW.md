# Review rules

Report a violation even when the code works.

## Block the change for

- A public API change that breaks callers without a version change, on Android or iOS.
- Behavior that differs between Android and iOS without saying why.
- Coroutine or Swift concurrency errors: lost cancellation, blocking the main thread, shared
  mutable state without protection.
- An error that is swallowed or replaced by a default.
- A secret, key or token in code, logs or workflow output.
- A build that reads a local path or `mavenLocal` by default. The local core override is opt-in.
- A workflow with more permissions than it needs, an action not pinned to a commit, or untrusted
  input expanded inside a shell step.

## Ask for

- A test that would fail without the change, including the negative case.
- Documentation updated in the same change as the behavior.
- Claims in the description backed by a command; anything not run said to be not run.
