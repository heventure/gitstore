package com.gitstore.app

import com.gitstore.app.domain.model.ParsedGitHubInput
import com.gitstore.app.domain.parser.GitHubInputParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubInputParserTest {

    @Test
    fun parseFullHttpsRepoUrl() {
        val result = GitHubInputParser.parse("https://github.com/mihonapp/mihon")
        assertTrue(result is ParsedGitHubInput.RepoTarget)
        val target = result as ParsedGitHubInput.RepoTarget
        assertEquals("mihonapp", target.owner)
        assertEquals("mihon", target.repo)
        assertNull(target.releaseTag)
    }

    @Test
    fun parseRepoUrlWithGitSuffixAndQueryAndFragment() {
        val result = GitHubInputParser.parse("https://www.github.com/localsend/localsend.git?tab=readme#install")
        assertEquals(
            ParsedGitHubInput.RepoTarget(owner = "localsend", repo = "localsend", releaseTag = null),
            result
        )
    }

    @Test
    fun parseReleaseTagUrl() {
        val result = GitHubInputParser.parse("https://github.com/JunkFood02/Seal/releases/tag/v1.13.1")
        assertEquals(
            ParsedGitHubInput.RepoTarget(owner = "JunkFood02", repo = "Seal", releaseTag = "v1.13.1"),
            result
        )
    }

    @Test
    fun parseReleasesPageUrl() {
        val result = GitHubInputParser.parse("https://github.com/TeamNewPipe/NewPipe/releases/latest")
        assertEquals(
            ParsedGitHubInput.RepoTarget(owner = "TeamNewPipe", repo = "NewPipe", releaseTag = null),
            result
        )
    }

    @Test
    fun parseBareGitHubDomainUrl() {
        val result = GitHubInputParser.parse("github.com/ImranR98/Obtainium.git")
        assertEquals(
            ParsedGitHubInput.RepoTarget(owner = "ImranR98", repo = "Obtainium", releaseTag = null),
            result
        )
    }

    @Test
    fun parseSshCloneUrl() {
        val result = GitHubInputParser.parse("git@github.com:termux/termux-app.git")
        assertEquals(
            ParsedGitHubInput.RepoTarget(owner = "termux", repo = "termux-app", releaseTag = null),
            result
        )
    }

    @Test
    fun parseOwnerRepoShorthand() {
        val result = GitHubInputParser.parse("RikkaApps/Shizuku")
        assertEquals(
            ParsedGitHubInput.RepoTarget(owner = "RikkaApps", repo = "Shizuku", releaseTag = null),
            result
        )
    }

    @Test
    fun parseAtAuthor() {
        val result = GitHubInputParser.parse("@mihonapp")
        assertEquals(ParsedGitHubInput.AuthorTarget("mihonapp"), result)
    }

    @Test
    fun parseAuthorProfileUrl() {
        val result = GitHubInputParser.parse("https://github.com/JunkFood02/")
        assertEquals(ParsedGitHubInput.AuthorTarget("JunkFood02"), result)
    }

    @Test
    fun parseOrgUrlAsAuthor() {
        val result = GitHubInputParser.parse("https://github.com/orgs/TeamNewPipe")
        assertEquals(ParsedGitHubInput.AuthorTarget("TeamNewPipe"), result)
    }

    @Test
    fun parseExplicitAuthorMode() {
        val result = GitHubInputParser.parse("breezy-weather", mode = "author")
        assertEquals(ParsedGitHubInput.AuthorTarget("breezy-weather"), result)
    }

    @Test
    fun parseReservedGitHubPathFallsBackToSearch() {
        val result = GitHubInputParser.parse("https://github.com/explore")
        assertTrue(result is ParsedGitHubInput.SearchQuery)
    }

    @Test
    fun parseKeywordQuery() {
        val result = GitHubInputParser.parse("manga reader android")
        assertEquals(ParsedGitHubInput.SearchQuery("manga reader android"), result)
    }

    @Test
    fun parseBlankInput() {
        val result = GitHubInputParser.parse("   ")
        assertEquals(ParsedGitHubInput.SearchQuery(""), result)
    }
}
