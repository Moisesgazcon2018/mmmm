package com.dime.app

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

class UploadWorker(appContext: Context, workerParams: WorkerParameters) :
    CoroutineWorker(appContext, workerParams) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .build()
        
    private val baseUrl = "https://inspection-sister-wondering-ask.trycloudflare.com/api"

    override suspend fun doWork(): Result {
        val outputDirStr = inputData.getString("OUTPUT_DIR") ?: return Result.failure()
        val token = inputData.getString("TOKEN") ?: return Result.failure()
        val customName = inputData.getString("CUSTOM_NAME") ?: "Video_Mobile_${System.currentTimeMillis()}.mp4"

        val outputDir = File(outputDirStr)
        if (!outputDir.exists() || !outputDir.isDirectory) return Result.failure()

        val tsFiles = outputDir.listFiles { file -> file.name.endsWith(".ts") }
            ?.sortedBy { it.name } ?: emptyList()

        if (tsFiles.isEmpty()) return Result.failure()

        val uploadId = "up-${UUID.randomUUID().toString().replace("-", "").take(28)}"
        val totalChunks = tsFiles.size

        try {
            for ((index, file) in tsFiles.withIndex()) {
                val success = uploadTsChunk(uploadId, token, index, totalChunks, file, customName)
                if (!success) {
                    outputDir.deleteRecursively()
                    return Result.retry()
                }
            }

            val finalizeSuccess = finalizeUpload(uploadId, token, customName)
            outputDir.deleteRecursively()
            
            return if (finalizeSuccess) Result.success() else Result.retry()

        } catch (e: Exception) {
            e.printStackTrace()
            outputDir.deleteRecursively()
            return Result.failure()
        }
    }

    private fun uploadTsChunk(uploadId: String, token: String, chunkIndex: Int, totalChunks: Int, file: File, videoName: String): Boolean {
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("upload_id", uploadId)
            .addFormDataPart("filename", videoName)
            .addFormDataPart("chunk_index", chunkIndex.toString())
            .addFormDataPart("total_chunks", totalChunks.toString())
            .addFormDataPart("chunk", file.name, file.asRequestBody("video/mp2t".toMediaTypeOrNull()))
            .build()

        val request = Request.Builder()
            .url("$baseUrl/upload/chunk")
            .addHeader("x-upload-token", token)
            .post(requestBody)
            .build()

        return client.newCall(request).execute().use { it.isSuccessful }
    }

    private fun finalizeUpload(uploadId: String, token: String, videoName: String): Boolean {
        val manifestJson = "[{\"filename\":\"$videoName\"}]"
        
        val assignmentsJson = "{\"assignments\":[],\"container_portadas\":{},\"descriptions\":{}}"

        val formBody = FormBody.Builder()
            .add("upload_id", uploadId)
            .add("carpeta", "")
            .add("portada_mode", "container")
            .add("generate_quick", "1")
            .add("manifest", manifestJson)
            .add("parts_kind", "ts")
            .add("assignments", assignmentsJson)
            .build()

        val request = Request.Builder()
            .url("$baseUrl/upload/finalize")
            .addHeader("x-upload-token", token)
            .post(formBody)
            .build()

        return client.newCall(request).execute().use { it.isSuccessful }
    }
}
