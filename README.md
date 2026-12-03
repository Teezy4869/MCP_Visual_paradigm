# MCP_Visual_paradigm

Hai plugin cho **Visual Paradigm 18.1** chạy một MCP server bên trong VP, để **Claude Code** đọc và vẽ sơ đồ trong project `.vpp` đang mở.

| Thư mục | Plugin id | Cổng | Việc làm |
|---|---|---|---|
| [`vpmcp-server/`](vpmcp-server) | `vpmcp.server` | `127.0.0.1:8899/mcp` | Đọc sơ đồ (cấu trúc, định dạng, kiểm tra lỗi) và một bộ công cụ ghi cơ bản cho class / use case diagram |
| [`vpmcp-create/`](vpmcp-create) | `vpmcp.create` | `127.0.0.1:8900/mcp` | Tạo cả sơ đồ từ JSON: class, use case, activity (có swimlane), sequence, deployment, component, ... |

Hai plugin chạy song song: thường dùng `vpmcp.create` để vẽ và `vpmcp.server` để đọc lại, kiểm tra kết quả.

```
Claude Code ──HTTP (JSON-RPC, MCP Streamable HTTP)──▶ 127.0.0.1:8899  vpmcp.server ─┐
            └─────────────────────────────────────────▶ 127.0.0.1:8900  vpmcp.create ─┴▶ VP Open API ▶ project .vpp đang mở
```

## Nguồn gốc

Cả hai plugin dựa trên mã nguồn mở giấy phép MIT; giấy phép gốc được giữ nguyên trong từng thư mục.

- `vpmcp-server/` dựa trên [AvernusSoftware/VisualParadigmMcp](https://github.com/AvernusSoftware/VisualParadigmMcp) (© 2026 Avernus Software).
- `vpmcp-create/` dựa trên [Lang0000/vp-mcp-create](https://github.com/Lang0000/vp-mcp-create) (© 2026 Puchkov Max).

## Các cải tiến so với bản gốc

### vpmcp-server

- Thêm bộ công cụ UML (`tools/UmlTools.java`, `vp/UmlWriter.java`, `core/SimpleTool`, `core/ToolHandler`, `core/Params`):
  `list_diagrams`, `get_diagram_structure`, `validate_diagram`, `create_diagram`, `rename_diagram`, `add_actor`,
  `add_use_case`, `add_class`, `add_attribute`, `add_operation`, `add_association`, `add_generalization`,
  `add_dependency`, `add_include`, `add_extend`, `set_element_bounds`, `set_element_style`, `auto_layout`.
  Bản gốc chỉ có `get_diagram_by_url`. Danh sách đầy đủ: [`docs/supported-tools.md`](vpmcp-server/docs/supported-tools.md).
- Đăng ký các công cụ trên khi plugin khởi động (`VpMcpPlugin`), thêm JUnit 5 và test cho `Params`.
- Tài liệu: [`docs/`](vpmcp-server/docs), `ENVIRONMENT_REPORT.md`, `TEST_REPORT.md`.

### vpmcp-create

- **Package ẩn**: node chứa có `"hidden": true` thì các phần tử con vẫn vào package trong model nhưng không vẽ khung package trên sơ đồ.
- **Dùng lại quan hệ** (`"reuse": true` trên edge): hiện lại một quan hệ cùng loại đã có giữa hai phần tử thay vì tạo quan hệ mới. Vẽ lại một association trên sơ đồ thứ hai không còn sinh association trùng (trước đây làm bảng có hai khóa ngoại và code có thuộc tính trùng). So khớp theo model id, association khớp cả hai chiều.
- **Operation `{static}`** được đặt `Scope = classifier`, nên VP gạch chân như chuẩn UML.
- **Extend không còn ExtensionPoint tự sinh**: VP gắn một extension point không tên vào mỗi Extend mới, làm use case gốc có thêm ngăn "extension points". `create_diagram` bỏ nó đi; `update_element` có thêm tùy chọn `clear_extension_point` cho Extend đã vẽ.
- **Sequence diagram**: message có `"reply": true` là message trả về (mũi tên nét đứt, đóng activation của bên gửi), `"create": true` là message «create»; thanh activation được vẽ theo thứ tự message, lồng nhau khi gọi tiếp.
- **Đường nối cố định**: edge có `"points": [[x, y], ...]` giữ đúng tuyến đó thay vì để VP tự định tuyến.
- **Swimlane đặt tay**: với `layout: "none"`, swimlane và các cột lấy đúng `x, y, width, height` của partition; cột được gắn theo id của header (cách VP nhận diện cột), header không còn sinh thêm partition "PartitionN" thừa.

## Cài đặt (Windows)

Cần JDK 11+ (đã build bằng JDK 21). `openapi.jar` là thư viện của Visual Paradigm nên **không** có trong repo; lấy từ thư mục cài VP, ví dụ `C:\Program Files\Visual Paradigm 18.1\lib\openapi.jar`.

```powershell
# vpmcp-server: chép openapi.jar vào lib/ rồi build bằng Maven wrapper có sẵn
New-Item -ItemType Directory -Force vpmcp-server\lib
Copy-Item "C:\Program Files\Visual Paradigm 18.1\lib\openapi.jar" vpmcp-server\lib\
cd vpmcp-server; .\mvnw.cmd clean package; cd ..
```

```powershell
# vpmcp-create: dùng lại Maven wrapper của vpmcp-server, chỉ ra đường dẫn openapi.jar
.\vpmcp-server\mvnw.cmd -f vpmcp-create\pom.xml clean package "-Dvp.openapi=C:\Program Files\Visual Paradigm 18.1\lib\openapi.jar"
```

Chép plugin vào `%APPDATA%\VisualParadigm\plugins\` (mỗi plugin một thư mục chứa `plugin.xml`, `icons\` và `lib\<jar>`) rồi khởi động lại VP:

- `vpmcp-server`: thư mục `target\plugins\vpmcp.server` do Maven tạo.
- `vpmcp-create`: tạo thư mục `vpmcp.create` gồm `plugin.xml`, `icons\` và `lib\vpmcp.create.jar` (từ `target\vpmcp.create.jar`).

Trong VP, **Tools → MCP Server Status** và **Tools → MCP Create Server** cho biết server đang chạy.

## Kết nối với Claude Code

```powershell
claude mcp add --transport http visual-paradigm http://127.0.0.1:8899/mcp
claude mcp add --transport http vp-create http://127.0.0.1:8900/mcp
```

VP phải đang mở và có project trước khi Claude Code gọi công cụ. Mọi lệnh chạy trên luồng giao diện của VP; nếu VP đang mở một hộp thoại modal thì lệnh sẽ chờ rồi hết hạn.

## Giới hạn đã biết

- `vpmcp.create` đặt kiểu thuộc tính dưới dạng chữ, không tham chiếu tới lớp trong model.
- Sequence diagram: chưa có combined fragment (alt/opt/loop); nên thêm bằng tay.
- Chưa có System Context diagram; DFD không có trong Community Edition.
- Ẩn ngăn thuộc tính/phương thức của lớp chưa có setter đơn giản trong Open API, nên làm bằng tay.
- Ảnh xuất qua Open API trên bản Evaluation có watermark.

## Giấy phép

MIT, theo giấy phép của từng dự án gốc (xem `vpmcp-server/LICENSE` và `vpmcp-create/LICENSE`).
