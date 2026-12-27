#!/bin/sh
# If the commit just merged came from a pull request that is still being built, waits for that build to end.
head=$(gh api "repos/$GITHUB_REPOSITORY/commits/$GITHUB_SHA/pulls" --jq '.[0].head.sha // empty')
[ -n "$head" ] || exit 0
running() {
  gh api "repos/$GITHUB_REPOSITORY/actions/workflows/ci.yml/runs?event=pull_request&head_sha=$head" \
    --jq '.workflow_runs[] | select(.status != "completed") | .id'
}
while [ -n "$(running)" ]; do sleep 10; done
