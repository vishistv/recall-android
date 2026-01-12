package dev.vishistv.recall.sample

import android.content.Context
import dev.vishistv.recall.ModelSource
import java.io.File

/** The two files the sample fetches on first launch, pinned to one revision of the Hugging Face export. */
class ModelFiles(context: Context) {

    private val directory = File(context.filesDir, "models")

    val model = ModelSource.Download(
        url = "$REPOSITORY/onnx/model_quantized.onnx",
        destination = File(directory, "all-MiniLM-L6-v2.onnx"),
        expectedSha256 = "afdb6f1a0e45b715d0bb9b11772f032c399babd23bfc31fed1c170afc848bdb1",
    )

    val vocab = ModelSource.Download(
        url = "$REPOSITORY/vocab.txt",
        destination = File(directory, "vocab.txt"),
        expectedSha256 = "07eced375cec144d27c900241f3e339478dec958f92fddbc551f295c992038a3",
    )

    private companion object {
        const val REPOSITORY = "https://huggingface.co/Xenova/all-MiniLM-L6-v2/resolve/751bff37182d3f1213fa05d7196b954e230abad9"
    }
}
