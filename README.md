<p align="center">
  <img src="docs/wonledger-icons/wonledger-logo.svg" alt="원렛저 로고" width="88" />
</p>

<h1 align="center">원렛저 (WonLedger)</h1>

<p align="center">
  <strong>쓰는 순간 정리되는 100% 온디바이스 스마트 가계부</strong><br/>
  계좌·공동인증서 연결 없이 <b>Android 결제 알림 · 한글 영수증 OCR · AI 원비서</b>를<br/>
  토스(Toss)형 미니멀 모바일 웹 앱 경험으로 통합한 하이브리드 개인 재무 관리 서비스
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-SDK%2035%20(minSdk%2026)-3DDC84?logo=android&logoColor=white" alt="Android SDK 35" />
  <img src="https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.0" />
  <img src="https://img.shields.io/badge/UI-Offline%20WebView%20SPA-3182F6?logo=html5&logoColor=white" alt="Offline WebView SPA" />
  <img src="https://img.shields.io/badge/OCR-Google%20ML%20Kit%20Korean-4285F4" alt="ML Kit Korean OCR" />
  <img src="https://img.shields.io/badge/Unit%20Tests-17%2F17%20PASS-03B26C" alt="17/17 PASS" />
  <img src="https://img.shields.io/badge/Privacy-100%25%20On--Device-03B26C" alt="100% On-Device" />
</p>

<p align="center">
  <a href="https://ysh030224.github.io/WonLedger/">
    <img src="https://img.shields.io/badge/%F0%9F%8C%90%20Live%20Web%20Prototype-%EB%B0%94%EB%A1%9C%20%EC%B2%B4%ED%97%98%ED%95%98%EA%B8%B0-3182F6?style=for-the-badge" alt="Live Web Prototype" />
  </a>
</p>

---

## 🌐 웹 프로토타입 바로 체험하기

별도의 앱 설치나 로컬 서버 실행 없이, PC·모바일 브라우저에서 **24시간 언제든** 원렛저의 화면과 핵심 로직을 바로 체험할 수 있습니다.

- **접속 주소:** https://ysh030224.github.io/WonLedger/
- **브라우저 체험 도우미 제공 기능:**
  - **체험 내역 채우기 (8건):** 지출·수입·이체(예산 제외) 데이터를 한 번에 채워 홈 차트, 캘린더, 카테고리 분석, 원비서 AI 응답을 즉시 확인
  - **카카오페이 충전 + 결제 체험:** 페이 충전(`↔ 이체 · 예산 제외`)과 실제 가맹점 결제(`-지출`)가 지출 합계에 중복 합산되지 않고 분리 기록되는 흐름 시뮬레이션
  - **내 계좌 이동 쌍 매칭 승격 체험:** 은행 출금 5만 원(임시 지출)이 1.6초 뒤 입금 알림과 자동 매칭되어 `KB국민은행 → 토스뱅크 (↔ 50,000원 · 예산 제외)` 1건으로 교체되는 실시간 동작 확인
  - **온보딩 처음부터 다시 보기:** 최초 실행 1회 3단계 순차 온보딩 및 정중앙 완료 모달 전환 재실행

---

## 💡 기획 배경 (Why WonLedger?)

실제 Android 스마트폰 환경에서 기존 가계부 앱을 사용하며 겪은 4가지 구조적 문제를 정의하고, 이를 온디바이스 설계와 알림 분류 엔진으로 해결했습니다.

| 실제 사용 중 문제 | 기존 가계부의 한계 | 원렛저의 해결 방식 |
| --- | --- | --- |
| **다중 앱 3중 중복 집계** | 체크카드 1건 결제 시 토스·KB Pay·은행 출금 알림이 서로 다른 문구로 동시에 도착해 3배 지출로 기록 | 가맹점명 정규화 + **60초 교차 앱 중복 차단** + `eventId` 단위 큐 정리로 정확히 1건만 기록 |
| **페이 충전 · 내 계좌 이동 왜곡** | 카카오페이 충전이나 국민↔토스 본인 계좌 이동이 일반 지출/수입에 합산되어 월 예산이 무너짐 | **3중 이체 감지(키워드·페이/증권사·본인 별칭) + 90초 출금↔입금 쌍 매칭**으로 `이체(예산 제외)` 자동 분리 |
| **프라이버시 & 가입 장벽** | 마이데이터 계좌 연동, 공동인증서 로그인, 외부 클라우드 서버 저장을 필수 요구 | **Zero-Server 100% 온디바이스** — 기기 내 알림 접근 권한만으로 자동 기록, 생체인증 잠금 지원 |
| **수동 입력 피로 & 경직된 UI** | 영수증 품목별 수기 입력이 번거롭고, 월급일 기준이 다른 사용자가 날짜·기간을 자유롭게 바꾸기 어려움 | **Google ML Kit 한글 영수증 OCR 분해**, 음성·한 문장 입력, **전 탭 통합 수동 `연·월·일` 스텝퍼 시트** 제공 |

---

## ✨ 핵심 기능 상세

### 1. 다중 앱 3중 결제 중복 차단 & 토스형 2줄 푸시 알림
- **가맹점명 정규화:** 계좌 마스킹(`937702-**-`), `(일시불)`, `체크카드출금`, `(주)`, 잘린 숫자 조각을 정제해 서로 다른 금융 앱에서 온 알림도 동일한 가맹점명으로 추출합니다.
- **브랜드명 보존 & 오차단 방지 가드:** 금융 접미사 경계 조건을 적용해 `롯데리아`, `하나로마트`, `현대백화점`, `카카오T` 같은 상호 훼손을 방지하며, 60초 내 같은 금액이더라도 상호가 명확히 다른 결제(예: `GS25 2,000원` → `메가커피 2,000원`)는 정상적으로 2건 모두 보존합니다.
- **토스형 간단 푸시 알림:** 장황한 원문 대신 금액과 핵심 분류가 즉시 읽히는 2줄 알림으로 안내합니다.

| 거래 유형 | 알림 제목 (금액 우선) | 알림 본문 (상대처 · 분류) | 중복 억제 정책 |
| --- | --- | --- | --- |
| **지출 · 결제** | `2,400원 결제` / `180,000원 결제 · 3개월 할부` | `발트페이먼츠 · 식비` | 동일 금액 60초 (상이 매장 예외) |
| **이체 · 충전** | `2,400원 페이 충전` / `50,000원 내 계좌 이동` | `카카오페이 충전 · 예산 제외` | 동일 금액 90초 (결제 트랙 비간섭) |
| **수입 · 입금** | `45,000원 입금` | `당근마켓 · 부수입` | 동일 금액 60초 (쌍 매칭 3차 미러 차단) |

### 2. 내 계좌 이동 · 페이 충전 3중 자동 감지 & 90초 쌍 매칭 엔진
- **T1 (즉시 키워드):** `자동충전`, `머니충전`, `페이충전`, `내 계좌`, `가져오기`, `채우기`, `오픈뱅킹`, `세이프박스`, `저금통` 등 명시 문구 감지 *(예외: `전기차충전소`는 지출 유지)*
- **T2 (페이/증권사 상대처):** 비승인 은행 입출금에서 `카카오페이`, `토스페이`, `네이버페이`, `페이코`, `당근페이`, `티머니` 및 11개 주요 증권사 이동을 자동 분리 *(실제 가맹점 결제와 타인 송금은 지출 유지)*
- **T3 (본인 별칭 매칭):** 등록된 본인 실명·계좌 별칭이 포함된 출금/입금 알림은 한쪽 알림만 도착해도 즉시 `이체`로 분류
- **90초 자동 쌍 매칭 (In-Place Upgrade):**
  - 예: `KB국민 출금 50,000원` 도착(임시 지출) → 4초 뒤 `신한/토스뱅크 입금 50,000원` 감지 → 기존 거래와 알림(`notificationId`)을 **`50,000원 내 계좌 이동 · 예산 제외`** 1건으로 인플레이스 교체하고, 후속 3차 토스 미러 입금 알림까지 차단합니다.
- **전역 예산 제외 일관성:** `isExpenseTx(tx)` / `isTransferTx(tx)` 헬퍼를 통해 `transfer` 유형은 홈·내역·대시보드·캘린더·차트·AI 코치 합계에서 100% 제외됩니다.

### 3. 1원 단위 예산 관리 · 5대 리포트 · 수동 날짜 제어 · 통합 검색
- **실시간 일 권장 예산:** `오늘 쓸 수 있는 돈 = (월 목표 예산 − 기간 총 지출) ÷ 남은 일수`를 1원 단위로 계산하며, 최근 6개월 월별 지출 흐름 바 차트와 카테고리별 지출 리스트를 제공합니다.
- **5대 예산·리포트 뷰:** 대시보드(전월 대비 MoM · 전주 대비 WoW 비교), 카테고리 분석, 시간대별 차트(+ 가로 확대 모달), 일별 가계부 캘린더(날짜 선택 시 상단 수입·지출·순수지 즉시 연동 + 내역 추가·수정·삭제 Undo), 예정 항목(구독·카드 할부)을 지원합니다.
- **전 탭 통합 수동 날짜 조정 시트:** 홈·내역·대시보드·캘린더 어디서나 동일한 소프트블루 `📅 날짜 조정` 버튼으로 3열 수동 `연·월·일` 스텝퍼(직접 입력 + `− / +`, 말일·연도 넘김 자동 보정, 빠른 프리셋)를 열 수 있습니다.
- **상단 헤더 통합 검색 & 3유형 필터:** 상단 헤더의 돋보기(`🔍`)를 누르면 헤더 바로 아래 맨 위에 `어디서 썼는지 검색해 보세요` 검색창이 열리며, 내역 탭의 `전체 | 지출 | 수입 | 이체` 필터 및 `최신순/금액순` 정렬과 함께 실시간으로 필터링됩니다.
- **최초 1회 순차 온보딩 & 테마 동기화:** 최초 실행 시 한 줄씩 나타나는 3단계 온보딩과 진입 직전 정중앙 `알림 연동이 끝났어요` 완료 모달을 제공하며, 완료 후 다음 실행부터는 바로 홈 화면으로 진입합니다. 아이스톤 라이트(`#EBF2FE`) ↔ 다크(`#101012`) 모드 전환 시 Android 시스템 상태바 색상도 자동 동기화됩니다.

### 4. 온디바이스 한글 영수증 OCR & 실거래 기반 AI 원비서
- **Google ML Kit 한글 영수증 공간 파서:** 단순 텍스트 나열의 한계를 해결하기 위해 `SpatialLine` 좌표(`centerY` 허용 오차 + `horizontalOverlapRatio ≥ 0.35` 동일 열 오병합 방지)로 품목명과 단가·수량·금액을 정확히 행 병합합니다. OCR 공백 쉼표(`48, 000`)·마침표(`12.000`)를 정규화하고 부가세·과세물품가액·카드 마스킹(`4273-52**`)을 자동 필터링합니다.
- **빠른 멀티모달 입력:** 중앙 `+` 버튼에서 직접 입력, 영수증 촬영/갤러리 OCR, 음성 입력(`SpeechRecognizer`), 한 문장 자연어 입력(외화 `$/¥/€` 환산 및 `N개월 할부` 자동 분해)을 지원합니다.
- **AI 원비서 & 보안 설정:** 스마트폰 로컬 장부를 기반으로 순수지·카테고리 지출·소비 패턴·일반 대화를 의도별로 구분해 답변하며, 질문 복잡도에 비례한 동적 사고시간 표시, 대화 기록 드로어, AI 재무 메모장, 생체인증 잠금(`BiometricPrompt`)을 제공합니다.

---

## 🏗️ 시스템 아키텍처

OS 수준 권한과 실시간 처리가 필요한 기능은 **Kotlin 네이티브**에, 빠르고 일관된 60fps UI/UX는 **Zero-CDN 오프라인 WebView SPA**에 분리 배치해 단일 UI 코드베이스로 Android 앱과 웹 프로토타입을 동시에 지원합니다.

```text
[외부 금융 앱 푸시 (42+개) · 카메라/갤러리 · 음성 · 생체인증]
                             │
                             ▼
┌────────────────────────────────────────────────────────────────┐
│  Android Native Layer (Kotlin 2.0 · Android SDK 35)            │
│  ├─ PaymentNotificationListener                                │
│  │   · 실시간 StatusBarNotification 수신 및 대기 큐 관리        │
│  │   · 토스형 2줄 푸시 배너 출력 (동일 ID 인플레이스 교체)      │
│  ├─ PaymentNotificationProcessor (Pure Kotlin · No Android Dep)│
│  │   · 가맹점명 정제 · 60초 다중 앱 중복 차단                  │
│  │   · T1/T2/T3 이체 감지 · 90초 출금↔입금 쌍 매칭             │
│  └─ MainActivity & AndroidBridge (@JavascriptInterface)        │
│      · BroadcastReceiver + eventId 단위 큐 소비                │
│      · ML Kit Korean OCR 공간 파서 · Biometric · WindowInsets  │
└────────────────────────────┬───────────────────────────────────┘
                             │ evalJs / AndroidBridge
                             ▼
┌────────────────────────────────────────────────────────────────┐
│  Offline WebView SPA (app/src/main/assets/index.html)          │
│  ├─ 5-Tab 토스형 UI (홈 · 내역 · 중앙 + · 예산 · 원비서)        │
│  ├─ 아이스톤 라이트(#EBF2FE) ↔ 다크(#101012) 토큰 동기화        │
│  ├─ 100% 로컬 저장소(localStorage) · isExpenseTx 이체 제외      │
│  └─ 전역 escapeHtml() Stored XSS 방어 · Zero-CDN 즉시 로딩     │
└────────────────────────────────────────────────────────────────┘
```

### JS ↔ Kotlin 주요 브릿지 인터페이스 (`AndroidBridge`)

| 방향 | 메서드 / 콜백 | 역할 |
| --- | --- | --- |
| `Kotlin → JS` | `window.onNativePayment(...)` | 실시간 결제·입금·이체 및 `replaceEventId` 쌍 매칭 승격 반영 |
| `Kotlin → JS` | `window.onReceiptOcrResult(...)` | ML Kit 공간 파싱으로 분해된 영수증 품목 JSON 및 원본 미리보기 전달 |
| `JS → Kotlin` | `openNotificationSettings()` / `isNotificationServiceEnabled()` | Android OS 알림 접근 권한 확인 및 설정 화면 이동 |
| `JS → Kotlin` | `captureReceiptCamera()` / `pickReceiptGallery()` | `FileProvider` 기반 카메라 촬영 및 갤러리 영수증 선택 |
| `JS → Kotlin` | `startVoiceInput()` / `authenticateBiometric()` | 네이티브 한국어 음성 인식 및 생체인증 잠금 해제 |
| `JS → Kotlin` | `setSurfaceColor(hex, isDark)` | 라이트/다크 모드 전환 시 Android 시스템 상태바·내비게이션바 색상 동기화 |

---

## 🛠️ 기술 스택

| 영역 | 사용 기술 | 비고 |
| --- | --- | --- |
| **Android Native** | Kotlin 2.0, Android SDK 35 (`minSdk 26`), AndroidX Core/AppCompat | `NotificationListenerService`, `BiometricPrompt`, `SpeechRecognizer`, `WindowInsets` |
| **On-Device OCR** | Google ML Kit Text Recognition Korean (`16.0.1`) | 인터넷 없이 온디바이스 한글 영수증 인식 + 좌표 기반 행 병합 |
| **Frontend UI** | HTML5, CSS Custom Properties, Vanilla ES6 SPA | 외부 CDN 의존성 0개, 자체 유틸리티 CSS + 인라인 Lucide SVG 아이콘 |
| **Build & Test** | Gradle 8.13 (`--offline`), JDK 21 | 순수 Kotlin 엔진 분리로 오프라인 환경 단위 테스트 **17/17 PASS** |

---

## 🧪 품질 검증 · 보안 강화 & 트러블슈팅

| 구분 | 발견된 문제 / 리스크 | 근본 원인 해결 방법 | 검증 |
| --- | --- | --- | --- |
| **보안 · XSS** | 외부 SMS·메신저 알림 문자열을 통한 WebView Stored XSS 가능성 | 전역 `escapeHtml()` 도입 및 내역·리포트·캘린더·알림함·영수증 `innerHTML` 전수 이스케이프 | 완료 |
| **중복 오차단** | 60초 내 동일 금액 타 매장 결제(`GS25` → `메가커피`)가 중복 차단될 위험 | 블라인드 중복 차단은 일반 폴백 상호일 때만 허용, 양쪽 상호가 다르면 모두 보존 | TDD PASS |
| **쌍 매칭 엣지** | 계좌 출금+입금 쌍 매칭 후 3차 토스 미러 알림 유입 시 유령 수입 생성 | 쌍 매칭 시 `transfer` 레코드와 원본 방향 억제 레코드를 병행 기록해 3차 미러 차단 | TDD PASS |
| **상호 정제** | 브랜드 접두어 제거로 `롯데리아→리아`, `카카오T` 탈락 및 카드 헤더 오인식 | 금융 접미사/단어 경계 정규식 정교화 및 `(1234)승인` 헤더 줄 스킵 처리 | TDD PASS |
| **실기기 UI/큐** | 상단 상태바 겹침, 다크모드 배경 불일치, 앱 전환 순간 결제 이중 등록 | `WindowInsets` 안전 영역 패딩, `setSurfaceColor` 동기화, `eventId` 단위 큐 제거 | APK 검증 |

---

## 📂 프로젝트 구조

```text
WonLedger/
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/fincoach/app/
│       │   ├── MainActivity.kt                  # WebView 브릿지, ML Kit OCR 파서, 생체인증, WindowInsets
│       │   ├── PaymentNotificationListener.kt   # 실시간 결제 푸시 수신, 대기 큐, 토스형 푸시 출력
│       │   └── PaymentNotificationProcessor.kt  # 순수 Kotlin 중복 차단 · 3중 이체 감지 · 90초 쌍 매칭 엔진
│       ├── assets/
│       │   ├── index.html                       # 오프라인 완결형 토스 UI SPA (실제 Android 앱 탑재용)
│       │   └── wonledger-icons/                 # 원렛저 브랜드 SVG 로고 및 파비콘·앱 아이콘 세트
│       └── res/                                 # 적응형 런처 아이콘 및 FileProvider 설정
├── docs/                                        # GitHub Pages 정적 웹 프로토타입 배포 폴더
│   ├── index.html                               # 브라우저 체험 도우미 포함 웹 프로토타입
│   ├── wonledger-icons/
│   └── .nojekyll
├── gradle/wrapper/gradle-wrapper.properties
├── build.gradle.kts
├── gradle.properties
├── settings.gradle.kts
└── README.md
```

---

## 🚀 로컬 빌드 및 설치 방법

1. 저장소를 클론하거나 내려받습니다.
   ```bash
   git clone https://github.com/ysh030224/WonLedger.git
   ```
2. **Android Studio**에서 `WonLedger` 폴더를 **File → Open**으로 엽니다.
3. Gradle 동기화가 완료되면 USB 디버깅을 켠 안드로이드 스마트폰을 연결하고 **▶ (Run)** 을 눌러 설치합니다.
4. 최초 실행 시 3단계 온보딩 안내에서 **알림 접근 권한**을 허용하면 카드·은행·간편결제 알림이 자동으로 분류·기록됩니다.

---

## 🗺️ 향후 로드맵 (Next Milestones)

- **정기구독 결제일 D-3 해지 리마인더:** 반복 결제 패턴 감지 및 고정비 사전 알림
- **목표 저축 & 무지출 챌린지:** 캘린더 무지출 스탬프와 주간 예산 달성 배지 시스템
- **암호화 로컬 백업 · 복원:** 비밀번호 기반 암호화 파일로 서버 없이 안전한 기기 이전 지원
- **Android 홈 화면 네이티브 위젯:** 앱을 열지 않고 바탕화면에서 `오늘 쓸 수 있는 돈` 즉시 확인
