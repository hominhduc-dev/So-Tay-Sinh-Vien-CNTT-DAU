# Campus Handbook RAG · Sổ Tay Sinh Viên CNTT

A Vietnamese student handbook assistant that answers policy questions **from PDFs, cites the exact page, and says when the evidence is insufficient**. Academic staff can see which unanswered topics recur and decide what to document next.

**Java 21 · Spring Boot · Java Swing · PostgreSQL 16 / pgvector · PDFBox · Ollama**

[Run locally](#run-locally) · [Evaluation](#verification-and-evaluation) · [Vietnamese demo and configuration guide](docs/RAG-V2.md)

## Demo

**Student view.** Ask in Vietnamese, read the supporting excerpt, and open the cited page beside the answer. The topic sidebar changes the suggested staff-written questions without crowding the chat.

![Student chat with a Vietnamese answer, a source excerpt, and page 2 of the sample handbook](docs/images/rag-chat.png)

**Academic staff view.** Review grouped questions without evidence, distinguish unique students from total attempts, and flag topics early during a configured graduation period.

![Staff dashboard showing a weekly summary tab and example early graduation alerts](docs/images/rag-editor-gaps.png)

Both screenshots use synthetic demo data. The example handbook is not an official university policy document.

## Why this project

Students should not have to guess which PDF contains a rule, and staff should not have to answer the same navigation question repeatedly. This project grew out of a Computer Networking course project for IT students at Da Nang Architecture University. The original staff-authored FAQ and TCP desktop app still work; the portfolio extension adds free-text RAG, page-level evidence, and a feedback loop for missing content.

| Design decision | What it achieves |
| --- | --- |
| Keep page boundaries during PDF chunking | A citation can open a real page instead of pointing to a document as a whole. |
| Verify quotes on the server | The model returns a passage ID and excerpt. The server checks the quote and resolves the document and page; it does not accept model-invented page numbers. |
| Abstain if no supported answer is available | Missing evidence or invalid citations do not turn into guessed policy. |
| Count distinct students as well as attempts | Staff can prioritize gaps affecting more people without exposing student names or raw questions in the dashboard. |
| Keep RAG opt-in and support local inference | The curated FAQ does not require Ollama. With a local Ollama instance, PDF passages need not leave the machine. |

## Architecture

~~~mermaid
flowchart LR
    Swing["Java Swing desktop"] <-->|"TCP socket · framed JSON"| Server["Spring Boot · Java 21"]
    PDFs["Shared handbook PDFs"] -->|"PDFBox · page-aware chunks"| Server
    Server <-->|"Embeddings and structured answers"| Model["Local Ollama"]
    Server <-->|"Vector retrieval and gap aggregates"| DB["PostgreSQL 16 · pgvector"]
~~~

The client uses a persistent TCP socket, not HTTP; each request and reply is a length-prefixed UTF-8 JSON frame. Indexing is asynchronous and only available to academic staff. For free-text Q&A, the server retrieves a small set of candidate chunks, asks Ollama for a structured answer, then validates source excerpts before displaying them. An unmatched question can be grouped by exact match or embedding similarity for an in-app weekly summary or an early graduation alert.

## Run locally

Prerequisites: **JDK 21**, **Maven**, and **Docker Compose**. Copy `.env.example` to `.env`, and set DB_PASSWORD and JWT_SECRET. Keep demo accounts and the TCP service on a trusted local machine; do not expose the demo server to the internet.

~~~bash
git clone https://github.com/hominhduc-dev/campus-handbook-rag.git
cd campus-handbook-rag
# Prepare .env before starting services.
docker compose -f docker-compose.yml -f docker-compose.rag.yml up -d db ollama
docker compose -f docker-compose.yml -f docker-compose.rag.yml exec ollama ollama pull bge-m3
docker compose -f docker-compose.yml -f docker-compose.rag.yml exec ollama ollama pull qwen2.5:3b
docker compose -f docker-compose.yml -f docker-compose.rag.yml up -d --build server

mvn -f client/pom.xml package
java -jar client/target/tangthu-client.jar
~~~

1. Sign in as demo staff (GV001) using the local-only credentials documented in the [demo seed](server/src/main/resources/db/demo/V2__demo_data.sql). Open **Tài liệu**, select the demo PDF and click **Lập chỉ mục AI**.
2. Sign in as demo student (SV001) and try “Cần chuẩn bị gì cho buổi bảo vệ đồ án?”. The expected source is **page 2**. Then try a question the demo handbook does not answer.
3. To try reporting, switch back to staff and open **Câu hỏi chưa có nguồn**. Set a graduation date range and threshold to see early alerts. Read the [full guide](docs/RAG-V2.md) for the weekly window and settings.

## Verification and evaluation

- **28 server-side and 8 client-side Java tests passed** in local verification. Integration smoke tests used real PostgreSQL/pgvector and deterministic responses for the model API; they covered page citations, abstention, staff-only access and distinct-student counts.
- The [evaluation fixture](docs/eval/rag-demo.json) has **12 answerable questions and 5 insufficient-evidence questions**. The run below used the actual TCP entry point.
- Scope: shared handbook for one department. The project does not yet implement per-document permissions, OCR, or an AI chat history. A valid excerpt helps verify an answer; it does not guarantee that every generated sentence is correct.


### Real Ollama baseline (2026-12-18)

One sequential run against the synthetic demo PDF (six indexed chunks), after untimed warm-up. Stack: Ollama **0.11.11**, `bge-m3:latest` (F16), `qwen2.5:3b` (Q4_K_M), PostgreSQL **16.16** with pgvector, and an AMD EPYC 7763 cloud CPU host (9 visible logical CPUs, 9.7 GiB visible RAM, no GPU). The server was built from a local RAG v2 checkout based on `fd66cd0` with the staff-gap changes, not a clean build of this README revision.

| Check | Observed |
| --- | ---: |
| Cases attempted | 17 / 17 |
| Answered with an excerpt from the expected document and page | 0 / 12 |
| Correctly returned `NO_EVIDENCE` without citations | 5 / 5 |
| Service errors | 12 / 17 |
| Median end-to-end time, all attempts (includes failures) | 12.14 s |
| Median end-to-end time, completed requests (five abstentions only) | 2.77 s |

All 12 answerable requests hit a model timeout: one during generation (40 s limit) and eleven during query embedding (12 s limit). No answer was returned, so this run does **not** establish answer or citation accuracy. The next step is to rerun on the target hardware and measure embedding and generation separately before adjusting the time limits.

The original application specification is in [the Vietnamese implementation guide](docs/DAC-TA-TRIEN-KHAI.md). It describes the original FAQ, not the RAG extension.
