---
trigger: always_on
---

# Git Authorship & Commit Attribution Policy

- Never add `Co-Authored-By:` or any AI/assistant attribution trailers to git commits, PRs, or code comments.
- Never override `git config user.name`, `git config user.email`, `GIT_AUTHOR_*`, or `GIT_COMMITTER_*`.
- The repository owner is the sole git author and contributor on every commit and push.
- Commit every completed change locally on the current branch after verification passes; never push to remotes unless explicitly requested by the user.
