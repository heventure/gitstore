package com.gitstore.app.domain.parser

import com.gitstore.app.domain.model.ParsedGitHubInput

object GitHubInputParser {

    private val RESERVED_OWNERS = setOf(
        "about", "apps", "collections", "contact", "customer-stories", "enterprise",
        "events", "explore", "features", "gist", "issues", "join", "login", "logout",
        "marketplace", "new", "notifications", "orgs", "organizations", "pricing",
        "pulls", "search", "security", "settings", "signup", "site", "sponsors",
        "team", "topics", "trending", "users", "watching"
    )

    private val OWNER_REGEX = Regex("^[A-Za-z0-9](?:[A-Za-z0-9-]{0,37}[A-Za-z0-9])?$")
    private val REPO_REGEX = Regex("^[A-Za-z0-9._-]{1,100}$")
    private val SSH_REPO_REGEX = Regex(
        "^(?:ssh://)?git@github\\.com[:/]([^/\\s]+)/([^/\\s#?]+?)(?:\\.git)?/?$",
        RegexOption.IGNORE_CASE
    )
    private val HTTP_GITHUB_REGEX = Regex(
        "^(?:https?://)?(?:www\\.)?github\\.com/([^?#]*)(?:[?#].*)?$",
        RegexOption.IGNORE_CASE
    )

    fun parse(rawInput: String, mode: String = "auto"): ParsedGitHubInput {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return ParsedGitHubInput.SearchQuery("")
        }

        // Explicit mode overrides
        if (mode.equals("author", ignoreCase = true)) {
            val cleaned = trimmed.removePrefix("@").trim()
            val urlMatch = HTTP_GITHUB_REGEX.find(cleaned)
            if (urlMatch != null) {
                val segments = splitPath(urlMatch.groupValues[1])
                val candidate = if (segments.firstOrNull()?.equals("orgs", ignoreCase = true) == true) {
                    segments.getOrNull(1)
                } else {
                    segments.firstOrNull()
                }
                if (candidate != null && isValidOwner(candidate)) {
                    return ParsedGitHubInput.AuthorTarget(candidate)
                }
            }
            if (isValidOwner(cleaned)) {
                return ParsedGitHubInput.AuthorTarget(cleaned)
            }
            return ParsedGitHubInput.SearchQuery(trimmed)
        }

        if (mode.equals("repo", ignoreCase = true)) {
            parseRepoCandidate(trimmed)?.let { return it }
            return ParsedGitHubInput.SearchQuery(trimmed)
        }

        // Auto mode: SSH git@github.com:owner/repo.git
        SSH_REPO_REGEX.matchEntire(trimmed)?.let { match ->
            val owner = match.groupValues[1]
            val repo = sanitizeRepoName(match.groupValues[2])
            if (isValidOwner(owner) && isValidRepo(repo)) {
                return ParsedGitHubInput.RepoTarget(owner = owner, repo = repo)
            }
        }

        // Auto mode: Full or bare github.com URL
        HTTP_GITHUB_REGEX.matchEntire(trimmed)?.let { match ->
            val segments = splitPath(match.groupValues[1])
            if (segments.isEmpty()) {
                return ParsedGitHubInput.SearchQuery(trimmed)
            }

            if (segments[0].equals("orgs", ignoreCase = true) && segments.size >= 2) {
                val org = segments[1]
                if (OWNER_REGEX.matches(org)) {
                    return ParsedGitHubInput.AuthorTarget(owner = org)
                }
            }

            if (segments.size == 1) {
                val owner = segments[0]
                if (isValidOwner(owner)) {
                    return ParsedGitHubInput.AuthorTarget(owner = owner)
                }
                return ParsedGitHubInput.SearchQuery(trimmed)
            }

            val owner = segments[0]
            val repo = sanitizeRepoName(segments[1])
            if (isValidOwner(owner) && isValidRepo(repo)) {
                val releaseTag = extractReleaseTag(segments)
                return ParsedGitHubInput.RepoTarget(
                    owner = owner,
                    repo = repo,
                    releaseTag = releaseTag
                )
            }
            return ParsedGitHubInput.SearchQuery(trimmed)
        }

        // Auto mode: @author shorthand
        if (trimmed.startsWith("@") && !trimmed.contains(' ')) {
            val owner = trimmed.removePrefix("@").trimEnd('/')
            if (isValidOwner(owner)) {
                return ParsedGitHubInput.AuthorTarget(owner = owner)
            }
        }

        // Auto mode: owner/repo shorthand (avoid matching URLs of other hosts or phrases with spaces)
        if (!trimmed.contains(' ') && !trimmed.contains("://")) {
            val parts = trimmed.split('/')
            if (parts.size == 2 || (parts.size >= 3 && parts[2].equals("releases", ignoreCase = true))) {
                val owner = parts[0]
                val repo = sanitizeRepoName(parts[1])
                if (isValidOwner(owner) && isValidRepo(repo)) {
                    val releaseTag = extractReleaseTag(parts)
                    return ParsedGitHubInput.RepoTarget(
                        owner = owner,
                        repo = repo,
                        releaseTag = releaseTag
                    )
                }
            }
        }

        return ParsedGitHubInput.SearchQuery(trimmed)
    }

    private fun parseRepoCandidate(input: String): ParsedGitHubInput.RepoTarget? {
        SSH_REPO_REGEX.matchEntire(input)?.let { match ->
            val owner = match.groupValues[1]
            val repo = sanitizeRepoName(match.groupValues[2])
            if (isValidOwner(owner) && isValidRepo(repo)) {
                return ParsedGitHubInput.RepoTarget(owner = owner, repo = repo)
            }
        }
        HTTP_GITHUB_REGEX.matchEntire(input)?.let { match ->
            val segments = splitPath(match.groupValues[1])
            if (segments.size >= 2) {
                val owner = segments[0]
                val repo = sanitizeRepoName(segments[1])
                if (isValidOwner(owner) && isValidRepo(repo)) {
                    return ParsedGitHubInput.RepoTarget(
                        owner = owner,
                        repo = repo,
                        releaseTag = extractReleaseTag(segments)
                    )
                }
            }
        }
        if (!input.contains(' ') && !input.contains("://")) {
            val parts = input.split('/')
            if (parts.size >= 2) {
                val owner = parts[0]
                val repo = sanitizeRepoName(parts[1])
                if (isValidOwner(owner) && isValidRepo(repo)) {
                    return ParsedGitHubInput.RepoTarget(
                        owner = owner,
                        repo = repo,
                        releaseTag = extractReleaseTag(parts)
                    )
                }
            }
        }
        return null
    }

    private fun splitPath(path: String): List<String> =
        path.split('/').map { it.trim() }.filter { it.isNotEmpty() }

    private fun sanitizeRepoName(rawRepo: String): String =
        rawRepo.trim().removeSuffix(".git").trim()

    private fun extractReleaseTag(segments: List<String>): String? {
        if (segments.size >= 5 &&
            segments[2].equals("releases", ignoreCase = true) &&
            segments[3].equals("tag", ignoreCase = true)
        ) {
            return segments.subList(4, segments.size).joinToString("/").takeIf { it.isNotBlank() }
        }
        return null
    }

    private fun isValidOwner(owner: String): Boolean {
        if (!OWNER_REGEX.matches(owner)) return false
        return owner.lowercase() !in RESERVED_OWNERS
    }

    private fun isValidRepo(repo: String): Boolean {
        if (repo.isEmpty() || repo == "." || repo == "..") return false
        return REPO_REGEX.matches(repo)
    }
}
