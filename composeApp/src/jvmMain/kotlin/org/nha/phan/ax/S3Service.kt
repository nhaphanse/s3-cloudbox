package org.nha.phan.ax

import aws.sdk.kotlin.runtime.auth.credentials.StaticCredentialsProvider
import aws.sdk.kotlin.services.s3.S3Client
import aws.sdk.kotlin.services.s3.model.DeleteObjectRequest
import aws.sdk.kotlin.services.s3.model.GetObjectRequest
import aws.sdk.kotlin.services.s3.model.ListObjectsV2Request
import aws.sdk.kotlin.services.s3.model.PutObjectRequest
import aws.smithy.kotlin.runtime.content.ByteStream
import aws.smithy.kotlin.runtime.content.fromFile
import aws.smithy.kotlin.runtime.content.fromInputStream
import aws.smithy.kotlin.runtime.content.toByteArray
import aws.smithy.kotlin.runtime.content.writeToFile
import aws.smithy.kotlin.runtime.io.SdkBuffer
import aws.smithy.kotlin.runtime.net.url.Url
import java.io.File

class S3Service {
    private var client: S3Client? = null

    fun connect(config: S3Config) {
        println("[S3Service] Connecting with Region: ${config.region}, Endpoint: ${config.endpoint}, Access Key ID: ${config.accessKeyId}, Force Path Style: ${config.forcePathStyle}")
        client = S3Client {
            if (config.region.isBlank()) {
                region = "us-east-1"
            } else {
                region = config.region
            }
            endpointUrl = Url.parse(config.endpoint)
            forcePathStyle = config.forcePathStyle
            credentialsProvider = StaticCredentialsProvider {
                accessKeyId = config.accessKeyId
                secretAccessKey = config.secretAccessKey
            }
        }
    }

    suspend fun testConnection(config: S3Config): Result<Unit> {
        val s3 = client ?: return Result.failure(IllegalStateException("Client not initialized"))
        return try {
            s3.listBuckets()

            Result.success(Unit)
        } catch (e: Exception) {

            if (config.buckets.isNotEmpty()) {
                try {
                    s3.listObjectsV2(ListObjectsV2Request {
                        bucket = config.buckets.first()
                        maxKeys = 1
                    })
                    Result.success(Unit)
                } catch (e2: Exception) {
                    println("[S3Service] Test connection failed: ${e2.message}")
                    e2.printStackTrace()
                    Result.failure(e2)
                }
            } else {
                println("[S3Service] Test connection failed: ${e.message}")
                e.printStackTrace()
                Result.failure(e)
            }
        }
    }

    suspend fun listObjects(bucketName: String): List<S3Object> {
        val s3 = client ?: return emptyList()
        val response = s3.listObjectsV2(ListObjectsV2Request {
            bucket = bucketName
        })

        return response.contents?.map { obj ->
            S3Object(
                name = obj.key ?: "",
                modifiedDate = obj.lastModified?.let {
                    val instant = java.time.Instant.ofEpochSecond(it.epochSeconds)
                    java.time.LocalDateTime.ofInstant(instant, java.time.ZoneId.systemDefault())
                        .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                } ?: "",
                sizeBytes = obj.size ?: 0L
            )
        } ?: emptyList()
    }

    fun close() {
        client?.close()
    }

    suspend fun deleteObject(bucketName: String, key: String): Result<Unit> {
        val s3 = client ?: return Result.failure(IllegalStateException("Client not initialized"))
        return try {
            s3.deleteObject(DeleteObjectRequest {
                this.bucket = bucketName
                this.key = key
            })
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadObject(
        bucketName: String,
        key: String,
        file: File,
        onProgress: ((transferred: Long, total: Long) -> Unit)? = null
    ): Result<Unit> {

        val s3 = client ?: return Result.failure(IllegalStateException("Client not initialized"))

        return try {
            val totalSize = file.length()

            val inputStream = file.inputStream()

            val progressStream = object : java.io.FilterInputStream(inputStream) {
                var transferred = 0L

                override fun read(): Int {
                    val byte = super.read()
                    if (byte != -1) {
                        transferred++
                        onProgress?.invoke(transferred, totalSize)
                    }
                    return byte
                }

                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    val read = super.read(b, off, len)
                    if (read > 0) {
                        transferred += read
                        onProgress?.invoke(transferred, totalSize)
                    }
                    return read
                }
            }

            s3.putObject(
                PutObjectRequest {
                    bucket = bucketName
                    this.key = key
                    contentLength = totalSize
                    body = ByteStream.fromInputStream(progressStream, totalSize)
                }
            )

            Result.success(Unit)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadObject(
        bucketName: String,
        key: String,
        destinationFile: File,
        onProgress: ((transferred: Long, total: Long) -> Unit)? = null
    ): Result<Unit> {

        val s3 = client ?: return Result.failure(IllegalStateException("Client not initialized"))

        return try {
            s3.getObject(
                GetObjectRequest {
                    this.bucket = bucketName
                    this.key = key
                }
            ) { response ->

                val totalSize = response.contentLength ?: 0L
                onProgress?.invoke(0, totalSize)

                val body = response.body



                if (body != null) {
                    when (body) {

                        is ByteStream.ChannelStream -> {
                            val channel = body.readFrom()

                            println("totalSize = channel ${channel}")


                            destinationFile.outputStream().buffered().use { output ->
                                println("totalSize = hello ${response.body}")

                                var transferred = 0L
                                val sdkBuffer = SdkBuffer()
                                val chunkSize = 64 * 1024L // 64KB

                                while (true) {
                                    val read = channel.read(sdkBuffer, chunkSize)
                                    if (read == -1L) break

                                    // ✅ read EXACTLY the bytes we just received
                                    val chunk = sdkBuffer.readByteArray(read.toInt().toLong())

                                    output.write(chunk)

                                    transferred += read
                                    onProgress?.invoke(transferred, totalSize)
                                    println("totalSize = $totalSize")
                                }

                                output.flush()
                            }
                        }

                        else -> {
                            val bytes = body.toByteArray()
                            destinationFile.writeBytes(bytes)
                            onProgress?.invoke(bytes.size.toLong(), totalSize)
                        }
                    }
                }
            }

            Result.success(Unit)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
