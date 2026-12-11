package com.example.core.dsp

sealed class AudioError {
    data object TooLong : AudioError()
    data class UnsupportedCodec(val detail: String) : AudioError()
    data class UnsupportedLayout(val detail: String) : AudioError()
    data object CorruptOrEmpty : AudioError()
    data object AccessLost : AudioError()
    data class NoSpace(val requiredBytes: Long, val availableBytes: Long) : AudioError()
    data object PermissionDenied : AudioError()
    data object MicSilenced : AudioError()
    data object RecordFailed : AudioError()
    data object EncoderUnavailable : AudioError()
    data object VerifyFailed : AudioError()
    data object NothingToExport : AudioError()
}

enum class ProcessingStage {
    VALIDATING,
    DECODING,
    ANALYZING,
    EXPORTING,
    VERIFYING
}

sealed class OperationState<out T> {
    data object Idle : OperationState<Nothing>()
    data class Running(
        val stage: ProcessingStage,
        val framesDone: Long = 0L,
        val framesTotal: Long? = null
    ) : OperationState<Nothing>() {
        val progress: Float?
            get() = framesTotal?.takeIf { it > 0L }?.let { total ->
                (framesDone.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            }
    }
    data class Done<T>(val value: T) : OperationState<T>()
    data class Failed(val error: AudioError) : OperationState<Nothing>()
    data object Cancelled : OperationState<Nothing>()
}
