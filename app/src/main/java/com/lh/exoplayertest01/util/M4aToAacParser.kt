package com.lh.exoplayertest01.util

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.*

object M4aToAacParser {

    // 采样率表
    private val samplingFrequencies = intArrayOf(
        96000, 88200, 64000, 48000, 44100, 32000,
        24000, 22050, 16000, 12000, 11025, 8000, 7350
    )

    /**
     * 解析M4A文件并生成分析报告
     * @param inputPath M4A文件路径
     * @return 生成的文本文件路径
     */
    fun parseM4aFile(inputPath: String): String {
        val inputFile = File(inputPath)
        if (!inputFile.exists()) {
            throw IllegalArgumentException("输入文件不存在: $inputPath")
        }

        // 在同一目录下生成文本文件
        val parentDir = inputFile.parentFile ?: File(".")
        val baseName = inputFile.nameWithoutExtension
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val reportFile = File(parentDir, "${baseName}_analysis_$timestamp.txt")

        reportFile.bufferedWriter().use { writer ->
            // 写入标题
            writer.appendLine("=" .repeat(80))
            writer.appendLine("M4A文件解析报告")
            writer.appendLine("=" .repeat(80))
            writer.appendLine("输入文件: ${inputFile.absolutePath}")
            writer.appendLine("文件大小: ${inputFile.length()} bytes")
            writer.appendLine("生成时间: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())}")
            writer.appendLine("=" .repeat(80))
            writer.appendLine()

            RandomAccessFile(inputFile, "r").use { raf ->
                // 1. 解析文件结构
                writer.appendLine("【文件结构分析】")
                writer.appendLine("-" .repeat(80))
                parseAtoms(raf, writer)
                writer.appendLine()

                // 2. 提取AAC数据
                writer.appendLine("【AAC数据提取】")
                writer.appendLine("-" .repeat(80))
                val aacData = extractAacData(raf, writer)

                if (aacData.isEmpty()) {
                    writer.appendLine("错误: 未找到AAC数据")
                    return@use
                }

                writer.appendLine("成功提取AAC数据: ${aacData.size} bytes")
                writer.appendLine()

                // 3. 生成ADTS格式并写入详细信息
                writer.appendLine("【ADTS帧分析】")
                writer.appendLine("=" .repeat(80))
                writeAacFrameAnalysis(aacData, writer)
            }
        }

        return reportFile.absolutePath
    }

    /**
     * 解析MP4/M4A的Atom结构
     */
    private fun parseAtoms(raf: RandomAccessFile, writer: java.io.BufferedWriter) {
        var position = 0L
        raf.seek(0)
        val fileLength = raf.length()

        while (position < fileLength) {
            try {
                raf.seek(position)

                // 读取atom大小
                val sizeBytes = ByteArray(4)
                if (raf.read(sizeBytes) != 4) break
                var size = ByteBuffer.wrap(sizeBytes).order(ByteOrder.BIG_ENDIAN).int.toLong()

                // 读取atom类型
                val typeBytes = ByteArray(4)
                if (raf.read(typeBytes) != 4) break
                val type = String(typeBytes)

                writer.appendLine("Atom位置: $position")
                writer.appendLine("  ├─ 大小字节: ${sizeBytes.toHexString()} = $size bytes")
                writer.appendLine("  ├─ 类型字节: ${typeBytes.toHexString()} = '$type'")

                // 处理特殊的size值
                var headerSize = 8L
                when {
                    size == 1L -> {
                        // 使用64位扩展大小
                        val extSizeBytes = ByteArray(8)
                        raf.read(extSizeBytes)
                        size = ByteBuffer.wrap(extSizeBytes).order(ByteOrder.BIG_ENDIAN).long
                        headerSize = 16L
                        writer.appendLine("  ├─ 扩展大小: $size bytes (使用64位)")
                    }
                    size == 0L -> {
                        // atom延伸到文件末尾
                        size = fileLength - position
                        writer.appendLine("  ├─ 延伸到文件末尾: $size bytes")
                    }
                }

                writer.appendLine("  └─ 数据范围: ${position + headerSize} ~ ${position + size - 1}")

                when (type) {
                    "mdat" -> writer.appendLine("  ** 媒体数据Atom (mdat) - 包含实际的音频数据")
                    "ftyp" -> {
                        writer.appendLine("  ** 文件类型Atom (ftyp) - 定义文件类型和兼容性")
                        parseFtyp(raf, position + headerSize, size - headerSize, writer)
                    }
                    "moov" -> writer.appendLine("  ** 影片信息Atom (moov) - 包含所有元数据")
                    "mdhd" -> writer.appendLine("  ** 媒体头Atom (mdhd) - 媒体时间和持续时间")
                    "stsd" -> writer.appendLine("  ** 采样描述Atom (stsd) - 编解码器信息")
                    "free", "skip" -> writer.appendLine("  ** 空闲空间Atom ($type) - 可忽略")
                }

                position += if (size > 0) size else break

            } catch (e: Exception) {
                writer.appendLine("  错误: 解析atom时出错 - ${e.message}")
                break
            }
        }
    }

    /**
     * 解析ftyp Atom
     */
    private fun parseFtyp(raf: RandomAccessFile, offset: Long, size: Long, writer: java.io.BufferedWriter) {
        try {
            raf.seek(offset)

            if (size < 8) return

            val majorBrand = ByteArray(4)
            raf.read(majorBrand)
            writer.appendLine("     主品牌: ${String(majorBrand)}")

            val minorVersion = ByteArray(4)
            raf.read(minorVersion)
            val version = ByteBuffer.wrap(minorVersion).order(ByteOrder.BIG_ENDIAN).int
            writer.appendLine("     次版本: $version (${minorVersion.toHexString()})")

            // 读取兼容品牌
            var remaining = (size - 8).toInt()
            if (remaining > 0) {
                writer.append("     兼容品牌: ")
                while (remaining >= 4) {
                    val brand = ByteArray(4)
                    if (raf.read(brand) != 4) break
                    writer.append(String(brand) + " ")
                    remaining -= 4
                }
                writer.appendLine()
            }
        } catch (e: Exception) {
            writer.appendLine("     解析ftyp出错: ${e.message}")
        }
    }

    /**
     * 提取AAC原始数据
     */
    private fun extractAacData(raf: RandomAccessFile, writer: java.io.BufferedWriter): ByteArray {
        var position = 0L
        raf.seek(0)
        val fileLength = raf.length()

        while (position < fileLength) {
            try {
                raf.seek(position)

                // 读取atom大小
                val sizeBytes = ByteArray(4)
                if (raf.read(sizeBytes) != 4) break
                var size = ByteBuffer.wrap(sizeBytes).order(ByteOrder.BIG_ENDIAN).int.toLong()

                // 读取atom类型
                val typeBytes = ByteArray(4)
                if (raf.read(typeBytes) != 4) break
                val type = String(typeBytes)

                // 处理特殊的size值
                var headerSize = 8L
                when {
                    size == 1L -> {
                        // 使用64位扩展大小
                        val extSizeBytes = ByteArray(8)
                        if (raf.read(extSizeBytes) != 8) break
                        size = ByteBuffer.wrap(extSizeBytes).order(ByteOrder.BIG_ENDIAN).long
                        headerSize = 16L
                    }
                    size == 0L -> {
                        // atom延伸到文件末尾
                        size = fileLength - position
                    }
                }

                if (type == "mdat") {
                    writer.appendLine("定位到mdat atom: position=$position, size=$size, headerSize=$headerSize")

                    val dataSize = (size - headerSize).toInt()

                    // 验证数据大小
                    if (dataSize <= 0) {
                        writer.appendLine("错误: mdat数据大小无效: $dataSize")
                        return ByteArray(0)
                    }

                    if (dataSize > 100 * 1024 * 1024) { // 限制100MB
                        writer.appendLine("警告: mdat数据过大($dataSize bytes)，仅读取前10MB")
                        val limitedSize = 10 * 1024 * 1024
                        val data = ByteArray(limitedSize)
                        raf.seek(position + headerSize)
                        raf.read(data)
                        writer.appendLine("AAC原始数据大小: $limitedSize bytes (已限制)")
                        return data
                    }

                    writer.appendLine("AAC原始数据大小: $dataSize bytes")

                    val data = ByteArray(dataSize)
                    raf.seek(position + headerSize)
                    val bytesRead = raf.read(data)

                    if (bytesRead != dataSize) {
                        writer.appendLine("警告: 期望读取$dataSize bytes，实际读取$bytesRead bytes")
                    }

                    return data
                }

                position += if (size > 0 && size < fileLength) size else break

            } catch (e: Exception) {
                writer.appendLine("提取AAC数据时出错: ${e.message}")
                e.printStackTrace()
                break
            }
        }

        writer.appendLine("未找到mdat atom")
        return ByteArray(0)
    }

    /**
     * 分析并写入AAC帧信息
     */
    private fun writeAacFrameAnalysis(rawData: ByteArray, writer: java.io.BufferedWriter) {
        var frameNumber = 1
        var offset = 0
        val frameSize = 1024 // 每帧数据大小

        while (offset < rawData.size) {
            val currentFrameSize = minOf(frameSize, rawData.size - offset)
            val frameData = rawData.copyOfRange(offset, offset + currentFrameSize)

            // 生成ADTS头
            val adtsHeader = createAdtsHeader(
                profile = 2,              // AAC LC
                sampleRateIndex = 4,      // 44100 Hz
                channels = 2,             // 立体声
                frameLength = currentFrameSize + 7
            )

            if (frameNumber == 1) {
                // 第一帧：详细说明
                writeFirstFrameDetail(frameNumber, adtsHeader, frameData, writer)
            } else {
                // 后续帧：简洁格式
                writer.appendLine("帧$frameNumber: ${adtsHeader.toHexString()} == ${frameData.toHexString()}")
            }

            offset += currentFrameSize
            frameNumber++
        }

        writer.appendLine()
        writer.appendLine("-" .repeat(80))
        writer.appendLine("总计: ${frameNumber - 1} 帧")
    }

    /**
     * 写入第一帧的详细信息
     */
    private fun writeFirstFrameDetail(
        frameNumber: Int,
        header: ByteArray,
        data: ByteArray,
        writer: java.io.BufferedWriter
    ) {
        writer.appendLine()
        writer.appendLine("【第 $frameNumber 帧 - 详细分析】")
        writer.appendLine("-" .repeat(80))

        // 解析ADTS头各参数
        val syncword = ((header[0].toInt() and 0xFF) shl 4) or ((header[1].toInt() and 0xF0) shr 4)
        val id = (header[1].toInt() and 0x08) shr 3
        val layer = (header[1].toInt() and 0x06) shr 1
        val protectionAbsent = header[1].toInt() and 0x01

        val profile = ((header[2].toInt() and 0xC0) shr 6) + 1
        val samplingFreqIndex = (header[2].toInt() and 0x3C) shr 2
        val privateBit = (header[2].toInt() and 0x02) shr 1
        val channelConfig = ((header[2].toInt() and 0x01) shl 2) or ((header[3].toInt() and 0xC0) shr 6)

        val originalCopy = (header[3].toInt() and 0x20) shr 5
        val home = (header[3].toInt() and 0x10) shr 4
        val copyrightBit = (header[3].toInt() and 0x08) shr 3
        val copyrightStart = (header[3].toInt() and 0x04) shr 2

        val frameLength = ((header[3].toInt() and 0x03) shl 11) or
                ((header[4].toInt() and 0xFF) shl 3) or
                ((header[5].toInt() and 0xE0) shr 5)

        val bufferFullness = ((header[5].toInt() and 0x1F) shl 6) or
                ((header[6].toInt() and 0xFC) shr 2)

        val numberOfBlocks = header[6].toInt() and 0x03

        // ADTS头参数说明
        writer.appendLine("ADTS头参数解析:")
        writer.appendLine("  • 同步字(Syncword): 0x${syncword.toString(16).uppercase().padStart(3, '0')} (固定值0xFFF，用于帧同步)")
        writer.appendLine("  • ID: $id (${if (id == 0) "MPEG-4" else "MPEG-2"})")
        writer.appendLine("  • Layer: $layer (固定为0)")
        writer.appendLine("  • 保护位(Protection Absent): $protectionAbsent (${if (protectionAbsent == 1) "无CRC校验" else "有CRC校验"})")
        writer.appendLine("  • Profile: ${profile - 1} (${getProfileName(profile)})")
        writer.appendLine("  • 采样率索引: $samplingFreqIndex (${getSamplingFrequency(samplingFreqIndex)} Hz)")
        writer.appendLine("  • 私有位: $privateBit")
        writer.appendLine("  • 声道配置: $channelConfig (${getChannelName(channelConfig)})")
        writer.appendLine("  • 原始/拷贝: $originalCopy")
        writer.appendLine("  • 家用: $home")
        writer.appendLine("  • 版权位: $copyrightBit")
        writer.appendLine("  • 版权开始: $copyrightStart")
        writer.appendLine("  • 帧长度: $frameLength bytes (包含7字节ADTS头)")
        writer.appendLine("  • 缓冲区满度: $bufferFullness (0x7FF表示VBR)")
        writer.appendLine("  • 原始数据块数: $numberOfBlocks")
        writer.appendLine()

        writer.appendLine("ADTS头(7字节): ${header.toHexString()}")
        writer.appendLine("  字节0 [${header[0].toHexByte()}]: 同步字高8位")
        writer.appendLine("  字节1 [${header[1].toHexByte()}]: 同步字低4位 + ID + Layer + 保护位")
        writer.appendLine("  字节2 [${header[2].toHexByte()}]: Profile + 采样率索引 + 私有位 + 声道高位")
        writer.appendLine("  字节3 [${header[3].toHexByte()}]: 声道低位 + 原始 + 家用 + 版权 + 版权开始 + 帧长高2位")
        writer.appendLine("  字节4 [${header[4].toHexByte()}]: 帧长中8位")
        writer.appendLine("  字节5 [${header[5].toHexByte()}]: 帧长低3位 + 缓冲区满度高5位")
        writer.appendLine("  字节6 [${header[6].toHexByte()}]: 缓冲区满度低6位 + 数据块数")
        writer.appendLine()

        writer.appendLine("AAC数据(${data.size}字节): ${data.toHexString()}")
        writer.appendLine()
    }

    /**
     * 创建ADTS头（7字节）
     */
    private fun createAdtsHeader(
        profile: Int,
        sampleRateIndex: Int,
        channels: Int,
        frameLength: Int
    ): ByteArray {
        val adts = ByteArray(7)

        // Byte 0-1: Syncword (0xFFF) + ID + Layer + Protection
        adts[0] = 0xFF.toByte()
        adts[1] = 0xF1.toByte()

        // Byte 2: Profile + Sampling frequency index + Private + Channel (start)
        adts[2] = (((profile - 1) shl 6) or (sampleRateIndex shl 2) or (channels shr 2)).toByte()

        // Byte 3: Channel (end) + Original + Home + Copyright + Copyright start + Frame length (start)
        adts[3] = (((channels and 0x3) shl 6) or (frameLength shr 11)).toByte()

        // Byte 4-5: Frame length (middle + end) + Buffer fullness (start)
        adts[4] = ((frameLength shr 3) and 0xFF).toByte()
        adts[5] = (((frameLength and 0x7) shl 5) or 0x1F).toByte()

        // Byte 6: Buffer fullness (end) + Number of raw data blocks
        adts[6] = 0xFC.toByte()

        return adts
    }

    /**
     * 获取Profile名称
     */
    private fun getProfileName(profile: Int): String {
        return when (profile) {
            1 -> "AAC Main"
            2 -> "AAC LC (Low Complexity)"
            3 -> "AAC SSR (Scalable Sample Rate)"
            4 -> "AAC LTP (Long Term Prediction)"
            5 -> "SBR (Spectral Band Replication)"
            else -> "未知Profile"
        }
    }

    /**
     * 获取采样频率
     */
    private fun getSamplingFrequency(index: Int): String {
        return if (index < samplingFrequencies.size) {
            samplingFrequencies[index].toString()
        } else {
            "未知"
        }
    }

    /**
     * 获取声道名称
     */
    private fun getChannelName(config: Int): String {
        return when (config) {
            0 -> "定义在AOT中"
            1 -> "单声道(Center)"
            2 -> "立体声(L+R)"
            3 -> "三声道(L+R+Center)"
            4 -> "四声道(L+R+Center+Rear)"
            5 -> "五声道(L+R+Center+LS+RS)"
            6 -> "5.1声道(L+R+Center+LFE+LS+RS)"
            7 -> "7.1声道"
            else -> "未知声道配置"
        }
    }

    /**
     * 扩展函数：ByteArray转十六进制字符串
     */
    private fun ByteArray.toHexString(): String {
        return this.joinToString(" ") { "%02X".format(it) }
    }

    /**
     * 扩展函数：Byte转十六进制字符串
     */
    private fun Byte.toHexByte(): String {
        return "0x%02X".format(this)
    }
}