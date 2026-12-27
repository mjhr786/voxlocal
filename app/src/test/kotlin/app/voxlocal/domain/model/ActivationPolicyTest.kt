package app.voxlocal.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ActivationPolicyTest {
    @Test
    fun aFixtureIsRefusedBeforeAbiOrTheFileIsConsidered() {
        val decision = ActivationPolicy.decide(facts(entry(fixture = true, abi = "x86_64")))
        assertEquals(PolicyDecision.Deny(DownloadError.FixtureBlocked), decision)
    }

    @Test
    fun theWrongAbiEngineOrFormatIsIncompatible() {
        assertEquals(
            PolicyDecision.Deny(DownloadError.Incompatible),
            ActivationPolicy.decide(facts(entry(abi = "x86_64"))),
        )
        assertEquals(
            PolicyDecision.Deny(DownloadError.Incompatible),
            ActivationPolicy.decide(facts(entry(engineId = "other.cpp"))),
        )
        assertEquals(
            PolicyDecision.Deny(DownloadError.Incompatible),
            ActivationPolicy.decide(facts(entry(format = ModelFormat.Onnx))),
        )
    }

    @Test
    fun aBusyGateABadHashAMissingFileAndASizeMismatchAreRefused() {
        assertEquals(
            PolicyDecision.Deny(DownloadError.Busy),
            ActivationPolicy.decide(facts(entry(), idle = false)),
        )
        assertEquals(
            PolicyDecision.Deny(DownloadError.MissingFile),
            ActivationPolicy.decide(facts(entry(), exists = false)),
        )
        assertEquals(
            PolicyDecision.Deny(DownloadError.ChecksumMismatch),
            ActivationPolicy.decide(facts(entry(), sha = "not-the-catalog-hash")),
        )
        assertEquals(
            PolicyDecision.Deny(DownloadError.ChecksumMismatch),
            ActivationPolicy.decide(facts(entry(), stored = ChecksumResult.NotChecked)),
        )
        assertEquals(
            PolicyDecision.Deny(DownloadError.SizeMismatch),
            ActivationPolicy.decide(facts(entry(), remoteSize = null)),
        )
        assertEquals(
            PolicyDecision.Deny(DownloadError.SizeMismatch),
            ActivationPolicy.decide(facts(entry(), length = 5)),
        )
    }

    @Test
    fun failedVerifyingAndDownloadingCannotBecomeActive() {
        listOf(DownloadState.Failed, DownloadState.Verifying, DownloadState.Downloading).forEach { state ->
            assertEquals(
                PolicyDecision.Deny(DownloadError.Unknown),
                ActivationPolicy.decide(facts(entry(), state = state)),
            )
        }
    }

    @Test
    fun aDownloadedFileWhoseFreshHashMatchesCanBecomeActive() {
        assertEquals(PolicyDecision.Allow, ActivationPolicy.decide(facts(entry())))
    }

    @Test
    fun aPolishFileWithThePolishEngineCanBecomeActive() {
        assertEquals(PolicyDecision.Allow, ActivationPolicy.decide(facts(polishEntry())))
    }

    @Test
    fun theSpeechEngineOnAPolishRowIsIncompatible() {
        assertEquals(
            PolicyDecision.Deny(DownloadError.Incompatible),
            ActivationPolicy.decide(facts(polishEntry(engineId = ShippingEngine.ID))),
        )
        assertEquals(
            PolicyDecision.Deny(DownloadError.Incompatible),
            ActivationPolicy.decide(facts(entry(engineId = PolishEngine.ID))),
        )
    }

    private fun entry(
        fixture: Boolean = false,
        abi: String = ShippingEngine.ABI,
        engineId: String = ShippingEngine.ID,
        format: ModelFormat = ShippingEngine.FORMAT,
    ) = CatalogEntry(
        id = ModelId("sample-asr"),
        displayName = "Sample",
        version = "1",
        languages = listOf("en"),
        role = ModelRole.Speech,
        format = format,
        engineId = engineId,
        url = "https://example.invalid/sample.gguf",
        sizeBytes = 4,
        sha256Hex = "abcd",
        licenseName = "test",
        attribution = "test",
        minimumRamBytes = 0,
        abi = abi,
        isFixture = fixture,
    )

    private fun polishEntry(
        engineId: String = PolishEngine.ID,
    ) = entry(engineId = engineId).copy(
        id = ModelId("sample-polish"),
        role = ModelRole.Polish,
    )

    private fun facts(
        entry: CatalogEntry,
        state: DownloadState = DownloadState.Downloaded,
        stored: ChecksumResult = ChecksumResult.Match,
        remoteSize: Long? = 4,
        exists: Boolean = true,
        length: Long = 4,
        sha: String? = "abcd",
        idle: Boolean = true,
        sole: Boolean = false,
    ) = ActivationFacts(
        entry = entry,
        state = state,
        checksumResult = stored,
        remoteSize = remoteSize,
        fileExists = exists,
        fileLength = length,
        freshSha256 = sha,
        inferenceIdle = idle,
        alreadySoleActive = sole,
    )
}
