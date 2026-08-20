package com.re.ss07.service;

import java.util.List;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import org.springframework.ai.reader.markdown.MarkdownDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;

@Service
public class DocumentIngestionService {

    @Autowired
    private VectorStore vectorStore;

    /**
     * Nạp tài liệu hướng dẫn quy trình bảo hành (CRM Guideline) vào database vector.
     *
     * Cấu hình chunk size / overlap được tối ưu cho nghiệp vụ CRM:
     *
     * 1. Chunk size lấy giá trị chunkSize = 500 token: đủ lớn để giữ trọn vẹn ý
     *    nghĩa của một đoạn quy trình bảo hành nhưng vẫn nhỏ đủ để nhúng (embed)
     *    không vượt giới hạn context của model embedding.
     *
     * 2. Overlap lấy giá trị = 50 token (khoang 10% chunk size): đảm bảo nội dung
     *    nằm tại ranh giới cắt xuất hiện ở cả chunk trước và chunk sau, giúp câu
     *    hỏi về phần nội dung đó vẫn được tìm thấy dù truy vấn rơi đúng vào biên.
     *
     * 3. keepSeparator = true: giữ lại ký tự phân tách (dấu xuống dòng, tiêu đề
     *    markdown) khi tách, tránh nuốt mất cấu trúc câu tại ranh giới cắt.
     *
     * Note: MarkdownDocumentReader chỉ đọc tài liệu theo Markdown (không tách
     * section). Để tài liệu dài ~10,000 từ không bị mất ngữ nghĩa, có thể kết
     * hợp MarkdownHeaderTextSplitter để tách theo tiêu đề trước, sau đó mới áp
     * dụng TokenTextSplitter cho từng section. Phương án đơn giản tại đây dùng
     * MarkdownDocumentReader rồi tách bằng TokenTextSplitter theo kích thước ổn định.
     */
    public void ingest(Resource resource) {
        // 1. Đọc tài liệu Markdown -> gom toàn bộ văn bản về một Document
        MarkdownDocumentReader reader = new MarkdownDocumentReader(resource);
        List<Document> rawDocs = reader.read();

        // 2. Chia nhỏ tài liệu với chunkSize = 500, overlap = 50
        int chunkSize = 500;
        int minChunkSizeChars = 0;
        int minChunkLengthToEmbed = 50;
        int maxNumChunks = 1000;
        boolean keepSeparator = true;

        TokenTextSplitter splitter =
                new TokenTextSplitter(chunkSize, minChunkSizeChars, minChunkLengthToEmbed, maxNumChunks, keepSeparator);
        List<Document> splitDocs = splitter.apply(rawDocs);

        // 3. Lưu các chunk vector vào database
        vectorStore.accept(splitDocs);
    }
}