# SS07-BT03 - Đọc hiểu & Dò lỗi: Khắc phục lỗi chia nhỏ văn bản sai cách (Bad Chunking Strategy)

## Phân tích lỗi sai & Hiện tượng

Lỗi cốt lõi nằm ở tham số chunkSize trong cấu hình `TokenTextSplitter(100, 0, 1, 1000, true)`.

- `chunkSize = 100` quá nhỏ. Tài liệu hướng dẫn quy trình bảo hành dài ~10,000 từ bị cắt
  thành hàng nghìn chunk nhỏ, mỗi chunk chỉ chứa vài câu rời rạc. Câu văn mất hết quan hệ
  ngữ nghĩa với phần trước và sau, nên khi nhúng (embed), vector của chunk chỉ mang nghĩa
  của một cụm từ ngắn, không đại diện cho toàn bộ quy trình bảo hành.

- Hiện tượng tại ranh giới cắt: một quy trình bảo hành đầy đủ ví dụ "Nếu thiết bị bị sọc
  màn hình sau 7 ngày mua thì được đổi mới hay sửa chữa, phụ thuộc tình trạng máy" bị cắt
  đứt giữa chừng. Ý 1 (đổi mới) nằm ở chunk A, ý 2 (sửa chữa) nằm ở chunk B, phần điều kiện
  nằm ở chunk khác. Khi truy vấn "đổi mới hay sửa chữa", không chunk nào chứa trọn hiểu biết
  đó, hoặc chunk chỉ còn phần thừa thiếu ngữ cảnh -> chatbot trả lời "tài liệu không đề cập"
  hoặc đưa giải pháp sai lệch. Đây chính là mất mát ngữ nghĩa (Semantic loss).

- `overlap = 0` khiến phần nội dung nằm đúng tại ranh giới cắt không xuất hiện ở bất kỳ
  chunk kề cạnh nào, làm triệt tiêu hoàn toàn khả năng nối ngữ nghĩa giữa các chunk.

## Giải pháp cấu hình Chunking tối ưu

- Tăng chunkSize lên khoảng 300-500 token. Với nghiệp vụ CRM bảo hành, 500 token đủ lớn
  để một chunk chứa trọn một quy trình/điều khoản bảo hành hoàn chỉnh nhưng vẫn nhỏ gọn
  để không vượt giới hạn embedding model.
- Thiết lập overlap khoảng 10% (50 token cho chunk size 500) để nội dung tại ranh giới cắt
  được ghi lại ở cả chunk trước và chunk sau, bảo toàn tính liên tục của câu văn.
- Đặt minChunkLengthToEmbed = một giá trị dương nhỏ (ví dụ 50) để loại bỏ các chunk rỗng
  hoặc quá ngắn không có ý nghĩa nhúng.
- Giữ keepSeparator = true để bảo toàn ký tự phân tách, tránh cắt ngang giữa câu.
- Nâng cao hơn: với tài liệu Markdown dài, ưu tiên tách theo tiêu đề (MarkdownHeaderTextSplitter)
  trước rồi mới tách từng section theo TokenTextSplitter. Cách này giữ đúng cấu trúc phân cấp
  quy trình bảo hành, giảm tối đa nguy cơ cắt sai ngữ nghĩa.

Mã nguồn refactor nằm tại `src/main/java/com/re/ss07/service/DocumentIngestionService.java`.

## Mã nguồn Java đề xuất sau khi refactor

```java
@Service
public class DocumentIngestionService {

    @Autowired
    private VectorStore vectorStore;

    public void ingest(Resource resource) {
        MarkdownDocumentReader reader = new MarkdownDocumentReader(resource);
        List<Document> rawDocs = reader.read();

        int chunkSize = 500;
        int minChunkSizeChars = 0;
        int minChunkLengthToEmbed = 50;
        int maxNumChunks = 1000;
        boolean keepSeparator = true;

        TokenTextSplitter splitter =
                new TokenTextSplitter(chunkSize, minChunkSizeChars, minChunkLengthToEmbed, maxNumChunks, keepSeparator);
        List<Document> splitDocs = splitter.apply(rawDocs);

        vectorStore.accept(splitDocs);
    }
}
```