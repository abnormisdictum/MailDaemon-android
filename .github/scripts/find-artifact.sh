#!/bin/sh
# Prints the id of the newest artifact with the given name, or nothing. Artifacts made by forks don't count.
gh api "repos/$GITHUB_REPOSITORY/actions/artifacts?name=$1" --jq '
  [.artifacts[] | select(.expired | not) | select(.workflow_run.head_repository_id == .workflow_run.repository_id)]
  | max_by(.created_at) | .id // empty'
