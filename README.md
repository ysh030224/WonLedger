<p align="center">
  <img src="docs/wonledger-icons/wonledger-logo.svg" alt="원렛저 로고" width="84" />
</p>

<h1 align="center">원렛저 (WonLedger)</h1>

<p align="center">
  <strong>쓰는 순간 정리되는 100% 온디바이스 스마트 가계부</strong><br/>
  계좌·공동인증서 연결 없이 Android 결제 알림 · 한글 영수증 OCR · AI 원비서를 하나로 통합한 하이브리드 모바일 앱
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-SDK%2035%20(minSdk%2026)-3DDC84?logo=android&logoColor=white" alt="Android SDK 35" />
  <img src="https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.0" />
  <img src="https://img.shields.io/badge/UI-Offline%20WebView%20SPA-3182F6?logo=html5&logoColor=white" alt="Offline WebView SPA" />
  <img src="https://img.shields.io/badge/OCR-Google%20ML%20Kit%20Korean-4285F4" alt="ML Kit Korean OCR" />
  <img src="https://img.shields.io/badge/Privacy-100%25%20On--Device-03B26C" alt="100% On-Device" />
</p>

---

## 🌐 웹 프로토타입 바로 체험하기

별도 앱 설치 없이 PC·모바일 브라우저에서 원렛저 UI와 핵심 흐름(온보딩, 지출·수입·이체 분리, 수동 날짜 조정, AI 원비서, 결제/계좌이동 시뮬레이션)을 바로 체험할 수 있습니다.

> 👉 **Live Demo:** https://ysh030224.github.io/WonLedger/

---

## 🎬 실기기 시연 영상 (Android)

<!--
  [영상 넣는 방법]
  1. GitHub 웹에서 이 README.md 오른쪽 상단의 연필(Edit) 버튼을 누릅니다.
  2. 스마트폰에서 녹화한 .mp4 파일을 이 주석 아래 빈 줄에 그대로 드래그 앤 드롭합니다.
  3. 업로드 링크가 자동으로 삽입되면 Commit changes를 누릅니다.
-->

*(실제 스마트폰에서 카드·은행·페이 푸시 3중 중복 차단, 계좌이동 이체 분리, 영수증 OCR이 동작하는 화면 녹화 영상을 여기에 첨부하세요.)*

---

## ✨ 핵심 기능

### 1. 다중 앱 3중 결제 중복 차단 & 토스형 푸시 알림
- 체크카드 1건 결제 시 **토스 · KB Pay · 은행 출금** 등 여러 앱에서 동시에 도착하는 푸시를 가맹점명 정규화 + 60초 교차 앱 중복 차단으로 **정확히 1건만 기록**합니다.
- 브랜드명 보존 정규식과 오차단 방지 가드로 동일 금액이라도 다른 매장 결제(예: GS25 → 메가커피)는 정상 분리합니다.
- 장황한 원문 대신 금액과 분류가 한눈에 들어오는 **토스형 2줄 푸시 알림**을 제공합니다.

### 2. 내 계좌 이동 · 페이 충전 3중 자동 감지 (`이체 · 예산 제외`)
- **T1 (즉시 키워드)**: 자동충전·머니충전·내 계좌·오픈뱅킹·세이프박스 등 명시 문구 감지
- **T2 (페이/증권사)**: 비승인 은행 입출금에서 카카오페이·토스페이·네이버페이·증권사 상대처 자동 분리 *(실제 가맹점 결제와 타인 송금은 지출 유지)*
- **T3 (본인 별칭)**: 설정에서 본인 실명·계좌 별칭을 등록하면 한쪽 알림만 와도 즉시 이체 분류
- **90초 자동 쌍 매칭**: 본인 계좌 출금 후 90초 내 동일 금액 입금이 감지되면 기존 지출을 중복 없이 **`내 계좌 이동 (예산 제외)` 1건으로 인플레이스 승격**하고 후속 3차 미러 알림까지 차단합니다.

### 3. 1원 단위 예산 · 5대 리포트 · 수동 날짜 조정
- `오늘 쓸 수 있는 돈 = (월 목표 예산 − 기간 지출) ÷ 남은 일수`를 1원 단위로 실시간 계산합니다.
- **홈 · 내역 · 대시보드 · 캘린더** 어디서나 동일한 **수동 연·월·일 3열 스텝퍼 바텀시트**로 기간과 기준일을 직접 조절할 수 있습니다.
- 내역 탭에서 **전체 | 지출 | 수입 | 이체** 3유형 필터와 `최신순` 옆 **콤팩트 돋보기(`🔍`) 토글 검색**, 거래 1탭 유형 수정을 지원합니다.

### 4. 온디바이스 한글 영수증 OCR & AI 원비서
- **Google ML Kit Korean Text Recognition**과 좌표(`centerY` / `horizontalOverlapRatio`) 기반 공간 행 병합 파서로 실물 영수증 품목을 정확히 분해합니다.
- 내 스마트폰에 쌓인 실거래 데이터를 바탕으로 질문 의도별 맞춤 분석, 대화 기록 관리, 절약 메모장, 생체인증 잠금(`BiometricPrompt`)을 제공합니다.

---

## 🏗️ 시스템 아키텍처

```text
[외부 금융 푸시 / 카메라 / 음성 / 생체인증]
                    │
                    ▼
┌──────────────────────────────────────────────────────────┐
│  Android Native Layer (Kotlin 2.0 · SDK 35)              │
│  ├─ PaymentNotificationListener : 실시간 푸시 수신 · 큐   │
│  ├─ PaymentNotificationProcessor: 순수 Kotlin 분류·중복엔진│
│  └─ MainActivity & AndroidBridge: ML Kit OCR · 생체 · UI │
└──────────────────────────┬───────────────────────────────┘
                           │ evalJs / @JavascriptInterface
                           ▼
┌──────────────────────────────────────────────────────────┐
│  Offline WebView SPA (app/src/main/assets/index.html)    │
│  ├─ 5-Tab 토스형 UI (홈 · 내역 · + · 예산 · 원비서)       │
│  ├─ 아이스톤 라이트(#EBF2FE) ↔ 다크(#101012) 원터치 전환  │
│  └─ 100% 로컬 저장 (localStorage) · escapeHtml XSS 방어  │
└──────────────────────────────────────────────────────────┘
```

---

## 🛠️ 기술 스택 및 검증

| 영역 | 기술 |
| --- | --- |
| **Android Native** | Kotlin 2.0, Android SDK 35 (`minSdk 26`), NotificationListenerService, BiometricPrompt, SpeechRecognizer |
| **On-Device OCR** | Google ML Kit Text Recognition Korean (`16.0.1`), 좌표 기반 `SpatialLine` 행 병합 파서 |
| **Frontend UI** | HTML5, CSS Variables (Zero-CDN Offline SPA), Vanilla ES6, 인라인 SVG 아이콘 |
| **품질 · 보안 검증** | 순수 Kotlin `PaymentNotificationProcessor` 단위 테스트 **17/17 PASS**, 전역 `escapeHtml()` Stored XSS 방어 |

---

## 📂 프로젝트 구조

```text
WonLedger/
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/fincoach/app/
│       │   ├── MainActivity.kt                  # WebView 브릿지, ML Kit OCR, 생체인증, WindowInsets
│       │   ├── PaymentNotificationListener.kt   # 실시간 결제 푸시 수신, 대기 큐, 토스형 푸시 출력
│       │   └── PaymentNotificationProcessor.kt  # 순수 Kotlin 중복 차단 · 3중 이체 감지 · 쌍 매칭 엔진
│       ├── assets/
│       │   ├── index.html                       # 오프라인 완결형 토스 UI SPA
│       │   └── wonledger-icons/                 # 원렛저 브랜드 로고 및 파비콘 세트
│       └── res/                                 # 적응형 런처 아이콘 및 FileProvider 설정
├── docs/                                        # GitHub Pages 웹 프로토타입 배포 폴더
│   ├── index.html                               # 브라우저 체험 도우미 패널 포함 웹 프로토타입
│   ├── wonledger-icons/
│   └── .nojekyll
├── build.gradle.kts
├── settings.gradle.kts
└── README.md
```

---

## 🚀 로컬 빌드 및 설치 방법

1. **Android Studio**에서 이 저장소 폴더를 **File → Open**으로 엽니다.
2. Gradle 동기화가 끝나면 안드로이드 스마트폰을 USB 디버깅으로 연결합니다.
3. 상단 **▶ (Run)** 버튼을 눌러 설치합니다.
4. 앱 최초 실행 시 온보딩 안내에 따라 **알림 접근 권한**을 허용하면 결제·입출금 알림이 자동 기록됩니다.

> 📦 **바로 설치용 APK:** 저장소 오른쪽 **`Releases`** 탭에서 최신 `app-debug.apk`를 내려받아 설치할 수 있습니다.
