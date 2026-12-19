package com.fincoach.app

import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

data class RawPushNotification(
    val packageName: String,
    val title: String,
    val body: String,
    val subText: String = "",
    val timestamp: Long
)

data class ProcessedEvent(
    val eventId: String,
    val notificationId: Int,
    val type: String,
    val merchant: String,
    val amount: Int,
    val category: String,
    val installments: Int,
    val timestamp: Long,
    val isRecharge: Boolean = false,
    val replaceEventId: String = "",
    val pushTitle: String,
    val pushBody: String
)

class PaymentNotificationProcessor {

    companion object {
        private const val EXPENSE_DEDUP_WINDOW_MS = 60_000L
        private const val TRANSFER_DEDUP_WINDOW_MS = 90_000L
        private const val PAIR_MERGE_WINDOW_MS = 90_000L
        private const val AGGREGATOR_BLIND_DEDUP_MS = 10_000L

        val TARGET_PACKAGES = setOf(
            // 신한
            "com.shcard.smartpay",
            "com.shinhan.sbanking",
            "com.shinhan.smartcaremgr",
            // KB국민
            "com.kbcard.cxh.appcard",
            "com.kbstar.kbbank",
            "com.kbstar.liivbank",
            "com.kbstar.starpush",
            // 삼성
            "kr.co.samsungcard.mpocket",
            "com.samsung.android.spay",
            "com.samsung.android.samsungpay.gear",
            // 현대 / 롯데 / 하나 / 우리 / 농협 / IBK / BC
            "com.hyundaicard.appcard",
            "com.lcacApp",
            "com.hanaskcard.paycla",
            "com.kebhana.hanapush",
            "com.hanabank.ebk.channel.android.hananbank",
            "com.wooricard.smartapp",
            "com.wooricard.wpay",
            "com.wooribank.smart.npib",
            "nh.smart.nhallonepay",
            "nh.smart.banking",
            "nh.smart.card",
            "kvp.jjy.MispAndroid320",
            "com.bccard.bcpay",
            "com.ibk.neobanking",
            "com.ibk.android.ionebank",
            // 인터넷은행 / 간편결제
            "com.kakaobank.channel",
            "com.kakaopay.app",
            "com.kbankwith.smartbank",
            "viva.republica.toss",
            "com.nhn.android.search",
            "com.nhn.android.nmap",
            "com.nhnent.payapp",
            "com.naverfin.payapp",
            "com.payco.android",
            "com.lotte.lpay",
            "com.ssg.serviceapp.android.egiftcertificate",
            "com.coupang.mobile",
            "com.coupang.mobile.eats",
            "com.towneers.www",
            // 문자(SMS) 및 메신저(알림톡 결제 문자 수신용)
            "com.kakao.talk",
            "com.samsung.android.messaging",
            "com.google.android.apps.messaging",
            "com.android.mms",
            "com.skt.prod.dialer"
        )

        val MESSENGER_PACKAGES = setOf(
            "com.kakao.talk",
            "com.samsung.android.messaging",
            "com.google.android.apps.messaging",
            "com.android.mms",
            "com.skt.prod.dialer"
        )

        val AGGREGATOR_PACKAGES = setOf(
            "viva.republica.toss",
            "com.banksalad.android"
        )

        private val FINANCIAL_HINTS = listOf(
            "카드", "페이", "은행", "계좌", "체크", "신용", "일시불", "할부",
            "승인", "출금", "입금", "잔액", "결제", "web발신", "알림톡", "신한",
            "국민", "kb", "삼성", "현대", "롯데", "하나", "우리", "농협", "nh",
            "기업", "ibk", "토스", "카카오뱅크", "카카오페이", "네이버페이", "케이뱅크",
            "충전", "이체", "송금"
        )

        private val IGNORE_KEYWORDS = listOf(
            "결제예정", "결제 예정", "출금예정", "출금 예정", "자동이체예정", "자동이체 예정", "납부예정", "납부 예정",
            "인증번호", "본인인증", "승인취소", "결제취소", "취소",
            "거절", "한도초과", "잔액부족", "광고", "혜택", "이벤트", "쿠폰", "설문", "안내드립니다",
            "걸음", "만보기", "보상 받기", "보상받기", "캐시적립", "포인트적립",
            "정산 요청", "정산요청", "송금 요청", "송금요청"
        )

        private val PHYSICAL_RECHARGE_KEYWORDS = listOf(
            "전기차충전", "충전소", "가스충전", "배터리충전", "핸드폰충전", "휴대폰충전"
        )

        private val GENERIC_MERCHANT_KEYS = setOf(
            "", "카드결제", "계좌입금", "내계좌이동", "페이충전", "체크카드", "신용카드", "체크", "신용",
            "결제했어요", "결제완료", "삼성월렛", "삼성월렛머니", "삼성페이", "삼성페이머니"
        )

        private val RECHARGE_KEYWORDS = listOf(
            "자동충전", "머니충전", "페이충전", "포인트충전", "캐시충전", "선불충전", "충전"
        )

        private val SELF_MOVE_KEYWORDS = listOf(
            "내 계좌", "내계좌", "본인계좌", "내 통장", "내통장",
            "가져오기", "가져왔어요", "채우기", "채웠어요",
            "옮기기", "옮겼어요", "옮김", "계좌이동",
            "세이프박스", "저금통", "모으기", "파킹통장", "비상금통장",
            "오픈뱅킹출금", "오픈뱅킹입금", "펌뱅킹출금", "펌뱅킹입금", "오픈뱅킹"
        )

        private val PAY_WALLET_TARGETS = listOf(
            "삼성월렛머니" to "삼성월렛머니",
            "삼성페이머니" to "삼성월렛머니",
            "삼성월렛" to "삼성월렛머니",
            "카카오페이머니" to "카카오페이",
            "카카오페이" to "카카오페이",
            "토스페이" to "토스페이",
            "토스머니" to "토스머니",
            "비바리퍼블리카" to "토스페이",
            "네이버페이" to "네이버페이",
            "네이버파이낸셜" to "네이버페이",
            "페이코" to "페이코",
            "당근페이" to "당근페이",
            "쿠페이" to "쿠페이",
            "스마일페이" to "스마일페이",
            "SSG페이" to "SSG페이",
            "엘페이" to "엘페이",
            "모바일티머니" to "티머니",
            "티머니" to "티머니",
            "캐시비" to "캐시비",
            "차이페이" to "차이페이",
            "제로페이" to "제로페이",
            "모니모" to "모니모"
        )

        private val SECURITIES_TARGETS = listOf(
            "토스증권", "카카오페이증권", "KB증권", "키움증권", "삼성증권",
            "미래에셋", "한국투자", "NH투자", "신한투자", "하나증권", "대신증권"
        )

        private val BANK_NAME_BY_PACKAGE = mapOf(
            "com.kbstar.kbbank" to "KB국민은행",
            "com.kbstar.liivbank" to "KB국민은행",
            "com.kbstar.starpush" to "KB국민은행",
            "com.kbcard.cxh.appcard" to "KB Pay",
            "com.shinhan.sbanking" to "신한은행",
            "com.shcard.smartpay" to "신한카드",
            "com.wooribank.smart.npib" to "우리은행",
            "com.hanabank.ebk.channel.android.hananbank" to "하나은행",
            "nh.smart.banking" to "NH농협",
            "com.ibk.android.ionebank" to "IBK기업은행",
            "com.ibk.neobanking" to "IBK기업은행",
            "com.kakaobank.channel" to "카카오뱅크",
            "com.kakaopay.app" to "카카오페이",
            "com.kbankwith.smartbank" to "케이뱅크",
            "viva.republica.toss" to "토스"
        )

        private val AMOUNT_REGEX = Regex("""([1-9][0-9]{0,2}(?:,[0-9]{3})+|[1-9][0-9]{1,7})\s*원""")
        private val INSTALLMENT_REGEX = Regex("""(\d+)\s*개월""")
        private val ACCOUNT_MASK_REGEX = Regex("""(?<!\d)(?:\d{2,6}-)+\*+(?:-[\d\*]*)*-?|\*+(?:-[\d\*]+)+-?""")
        private val CORP_PREFIX_REGEX = Regex("""(?:\(주\)|㈜|\(유\)|\(사\))\s*""")
        private val PAY_SUFFIX_REGEX = Regex("""\((?:일시불|할부|체크|신용|해외|국내)\)""")
        private val TRUNCATED_NUM_REGEX = Regex("""(?<=\s)(?:\d{1,3},\d{0,2}|\d{1,3}(?:,\d{3})*(?:\.{2,3}|…))(?=\s|$)""")
        private val BANK_TX_JARGON_REGEX = Regex(
            """(?:체크카드출금|신용카드출금|카드대금출금|카드출금|오픈뱅킹출금|오픈뱅킹입금|펌뱅킹출금|펌뱅킹입금|전자금융입금|전자금융출금|FBS출금|FBS입금|CMS출금|CMS입금|타행이체|타행입금|타행출금|당행이체|계좌이체|자동이체|스마트이체|간편이체|모바일입금|모바일출금|인터넷입금|인터넷출금|ATM입금|ATM출금|CD입금|CD출금|급여입금|예금입금|예금출금)""",
            RegexOption.IGNORE_CASE
        )
        private val PAY_BRAND_PREFIX_REGEX = Regex("""(?<=^|\s)(?:신한|국민|KB|삼성|현대|롯데|하나|우리|농협|NH|기업|IBK|토스|카카오|네이버|당근)페이(?=\s|$)""", RegexOption.IGNORE_CASE)
        private val CONVERSATIONAL_TX_REGEX = Regex(
            """(?:결제했어요|결제했습니다|결제되었어요|결제되었습니다|결제완료|사용했어요|사용했습니다|승인되었어요|승인되었습니다|출금되었어요|출금되었습니다|입금되었어요|입금되었습니다|이체했어요|이체되었어요|송금했어요|충전했어요|충전되었어요)[.!]*"""
        )
        private val BARE_COMMA_AMOUNT_REGEX = Regex("""(?<=\s)[1-9]\d{0,2}(?:,\d{3})+(?=\s|$)""")
        private val DYNAMIC_PAY_WALLET_REGEX = Regex(
            """([가-힣A-Za-z0-9]{1,10}(?:페이머니|월렛머니|페이|머니|월렛))(?!먼츠|먼트|퍼|스|지)"""
        )
        private val NON_WALLET_SUFFIXES = listOf(
            "어머니", "할머니", "아주머니", "주머니", "하모니", "페이퍼", "페이먼츠", "페이먼트", "스페이스", "페이스"
        )
    }

    private data class RecentRecord(
        val eventId: String,
        val notificationId: Int,
        val packageName: String,
        val type: String,
        val amount: Int,
        var normMerchant: String,
        val bankName: String,
        val isCardApproval: Boolean,
        val isCheckCardWithdrawal: Boolean,
        val isBankTransferLike: Boolean,
        val isAggregator: Boolean,
        val timestamp: Long,
        var upgradedToTransfer: Boolean = false
    )

    private val recentRecords = mutableListOf<RecentRecord>()
    private val seq = AtomicInteger(100)

    @Synchronized
    fun reset() {
        recentRecords.clear()
        seq.set(100)
    }

    @Synchronized
    fun process(raw: RawPushNotification, selfAliases: Set<String> = emptySet()): ProcessedEvent? {
        if (raw.packageName !in TARGET_PACKAGES) return null

        val combined = listOf(raw.title, raw.body, raw.subText)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (combined.isBlank()) return null

        if (IGNORE_KEYWORDS.any { combined.contains(it, ignoreCase = true) }) return null

        if (raw.packageName in MESSENGER_PACKAGES) {
            val hasHint = FINANCIAL_HINTS.any { combined.contains(it, ignoreCase = true) }
            if (!hasHint) return null
        }

        val hasPhysicalRecharge = PHYSICAL_RECHARGE_KEYWORDS.any { combined.contains(it, ignoreCase = true) }
        val hasRechargeWord = !hasPhysicalRecharge && RECHARGE_KEYWORDS.any { combined.contains(it, ignoreCase = true) }
        val hasSelfMoveWord = SELF_MOVE_KEYWORDS.any { combined.contains(it, ignoreCase = true) }
        val combinedNoPayNoun = combined.replace(Regex("""결제(?:계좌|수단|일|예정|은행)"""), "")
        val hasPurchasePayWord = combinedNoPayNoun.contains("결제")
        val isIncomeWord = combined.contains("입금") || combined.contains("송금받") ||
            combined.contains("받았어요") || (
            combined.contains("정산") &&
                !combined.contains("보냈") && !combined.contains("송금") &&
                !combined.contains("이체") && !combined.contains("출금") && !combined.contains("요청")
            )
        val isExpenseWord = combined.contains("승인") || hasPurchasePayWord ||
            combined.contains("출금") || combined.contains("사용") ||
            combined.contains("이체") || combined.contains("송금") || combined.contains("보냈어요")

        if (!isIncomeWord && !isExpenseWord && !hasRechargeWord && !hasSelfMoveWord) return null

        val cleanedForAmount = combined
            .replace(Regex("""(?:누적|잔액|이용가능|한도)\s*[:：]?\s*[0-9,]+\s*원"""), "")
        val amountMatch = AMOUNT_REGEX.find(cleanedForAmount) ?: AMOUNT_REGEX.find(combined) ?: return null
        val amount = amountMatch.groupValues[1].replace(",", "").toIntOrNull() ?: return null
        if (amount <= 0) return null

        val isCheckCardWithdrawal = combined.contains("체크카드출금") || combined.contains("카드출금")
        val isExplicitCardWord = combined.contains("승인") || combined.contains("일시불") ||
            combined.contains("할부") || combined.contains("카드결제") || combined.contains("페이결제")
        val isCardApproval = isExplicitCardWord || isCheckCardWithdrawal ||
            (hasPurchasePayWord && !hasRechargeWord)

        val isBankTransferLike = !isCardApproval && (
            combined.contains("출금") || combined.contains("입금") ||
                combined.contains("이체") || combined.contains("송금") ||
                combined.contains("보냈어요") || combined.contains("받았어요") ||
                combined.contains("오픈뱅킹") || combined.contains("펌뱅킹")
            )

        val isOutgoingP2P = combined.contains("님에게") || combined.contains("님께") ||
            combined.contains("보냈어요") || (combined.contains("송금") && !hasRechargeWord && !hasSelfMoveWord)
        val matchedWallet = detectPayWalletTarget(raw.body, raw.title, raw.packageName, isOutgoingP2P)
        val matchedSecurities = SECURITIES_TARGETS.firstOrNull { combined.contains(it, ignoreCase = true) }
        val cleanAliases = selfAliases.map { it.trim() }.filter { it.length >= 2 }
        val matchedSelfAlias = isBankTransferLike && cleanAliases.any { alias ->
            combined.contains(alias, ignoreCase = true)
        }

        // T1/T2/T3: 즉시 이체(내 계좌 이동 / 페이 충전) 판별
        var txType: String
        var isRecharge = false
        var transferMerchantHint = ""

        if (hasRechargeWord && !isExplicitCardWord && !hasPurchasePayWord) {
            txType = "transfer"
            isRecharge = true
            val wallet = matchedWallet ?: inferPayNameFromPackage(raw.packageName)
            transferMerchantHint = if (wallet.isNotEmpty()) "$wallet 충전" else "페이 충전"
        } else if (!isCardApproval && hasSelfMoveWord) {
            txType = "transfer"
            isRecharge = matchedWallet != null
            transferMerchantHint = if (matchedWallet != null) "$matchedWallet 충전" else "내 계좌 이동"
        } else if (isBankTransferLike && matchedWallet != null) {
            txType = "transfer"
            val isFromWalletToBank = isIncomeWord && !combined.contains("출금")
            isRecharge = !isFromWalletToBank
            transferMerchantHint = if (isFromWalletToBank) "$matchedWallet → 내 계좌" else "$matchedWallet 충전"
        } else if (isBankTransferLike && matchedSecurities != null) {
            txType = "transfer"
            isRecharge = false
            transferMerchantHint = "$matchedSecurities 계좌 이동"
        } else if (matchedSelfAlias) {
            txType = "transfer"
            isRecharge = false
            val bank = inferBankName(raw.packageName, raw.title)
            transferMerchantHint = if (bank.isNotEmpty()) "$bank 계좌 이동" else "내 계좌 이동"
        } else if (isIncomeWord && !combined.contains("승인") && !hasPurchasePayWord && !combined.contains("출금")) {
            txType = "income"
        } else {
            txType = "expense"
        }

        val installments = if (txType == "expense") {
            INSTALLMENT_REGEX.find(combined)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        } else 0

        val merchant = if (txType == "transfer" && transferMerchantHint.isNotEmpty()) {
            transferMerchantHint
        } else {
            extractMerchant(raw.body, raw.title, txType, combined)
        }
        val normMerchant = normalizeMerchantKey(merchant)
        val bankName = inferBankName(raw.packageName, raw.title)
        val isAggregator = raw.packageName in AGGREGATOR_PACKAGES && isCardApproval
        val now = raw.timestamp

        pruneExpired(now)

        // 1) 이체 중복 차단 + 선행 은행 출금(미등록 페이명) 90초 인플레이스 승격
        if (txType == "transfer") {
            val dupTransfer = recentRecords.any { rec ->
                rec.type == "transfer" &&
                    rec.amount == amount &&
                    abs(now - rec.timestamp) <= TRANSFER_DEDUP_WINDOW_MS
            }
            if (dupTransfer) return null

            val priorBankFunding = recentRecords.lastOrNull { rec ->
                rec.isBankTransferLike &&
                    !rec.upgradedToTransfer &&
                    (rec.type == "expense" || rec.type == "income") &&
                    rec.amount == amount &&
                    abs(now - rec.timestamp) <= TRANSFER_DEDUP_WINDOW_MS
            }
            val eventId = priorBankFunding?.eventId ?: nextEventId(now)
            val notifId = priorBankFunding?.notificationId ?: nextNotifId()
            val replaceId = priorBankFunding?.eventId ?: ""
            if (priorBankFunding != null) priorBankFunding.upgradedToTransfer = true

            val category = "계좌이동·충전"
            val (pushTitle, pushBody) = formatPushBanner(txType, merchant, amount, category, 0, isRecharge)
            recentRecords.add(
                RecentRecord(
                    eventId = eventId,
                    notificationId = notifId,
                    packageName = raw.packageName,
                    type = "transfer",
                    amount = amount,
                    normMerchant = normMerchant,
                    bankName = bankName,
                    isCardApproval = false,
                    isCheckCardWithdrawal = false,
                    isBankTransferLike = isBankTransferLike,
                    isAggregator = false,
                    timestamp = now,
                    upgradedToTransfer = priorBankFunding != null
                )
            )
            return ProcessedEvent(
                eventId = eventId,
                notificationId = notifId,
                type = "transfer",
                merchant = merchant,
                amount = amount,
                category = category,
                installments = 0,
                timestamp = now,
                isRecharge = isRecharge,
                replaceEventId = replaceId,
                pushTitle = pushTitle,
                pushBody = pushBody
            )
        }

        // 1-b) 선행 페이 충전(transfer) 직후 90초 내 미등록 상호의 은행 자금 출금(isBankTransferLike) 억제 (실제 가맹점 결제는 비간섭)
        if (isBankTransferLike) {
            val matchedPriorTransfer = recentRecords.any { rec ->
                rec.type == "transfer" &&
                    rec.amount == amount &&
                    abs(now - rec.timestamp) <= TRANSFER_DEDUP_WINDOW_MS
            }
            if (matchedPriorTransfer) return null
        }

        // 2-a) 제네릭 선행 알림 → 실제 가맹점 후행 알림 인플레이스 보강 (예: 삼성월렛 "8,000원 결제했어요." → "다이소 신월우성상가점")
        if ((txType == "expense" || txType == "income") && !isGenericMerchant(normMerchant)) {
            val genericPrev = recentRecords.lastOrNull { rec ->
                rec.type == txType &&
                    rec.amount == amount &&
                    !rec.upgradedToTransfer &&
                    abs(now - rec.timestamp) <= EXPENSE_DEDUP_WINDOW_MS &&
                    isGenericMerchant(rec.normMerchant)
            }
            if (genericPrev != null) {
                genericPrev.normMerchant = normMerchant
                val enrichedCat = guessCategory(merchant, txType)
                val (pushTitle, pushBody) = formatPushBanner(txType, merchant, amount, enrichedCat, installments, false)
                return ProcessedEvent(
                    eventId = genericPrev.eventId,
                    notificationId = genericPrev.notificationId,
                    type = txType,
                    merchant = merchant,
                    amount = amount,
                    category = enrichedCat,
                    installments = installments,
                    timestamp = now,
                    isRecharge = false,
                    replaceEventId = genericPrev.eventId,
                    pushTitle = pushTitle,
                    pushBody = pushBody
                )
            }
        }

        // 2-b) 동일 결제 / 동일 수입 크로스앱·동일앱 중복 차단 (60초)
        val duplicateSameType = recentRecords.any { rec ->
            if (rec.type != txType || rec.amount != amount) return@any false
            val delta = abs(now - rec.timestamp)
            if (delta > EXPENSE_DEDUP_WINDOW_MS) return@any false
            val samePkg = rec.packageName == raw.packageName
            val merchantMatches = merchantsMatch(normMerchant, rec.normMerchant)
            val incomingGeneric = isGenericMerchant(normMerchant)
            val prevGeneric = isGenericMerchant(rec.normMerchant)
            if (samePkg) {
                merchantMatches || incomingGeneric
            } else if (txType == "expense") {
                val eitherGeneric = incomingGeneric || prevGeneric
                merchantMatches || (incomingGeneric && !prevGeneric) || (
                    eitherGeneric && (
                        (isCheckCardWithdrawal && rec.isCardApproval) ||
                            (rec.isCheckCardWithdrawal && isCardApproval) ||
                            ((isAggregator || rec.isAggregator) && isCardApproval && rec.isCardApproval &&
                                delta <= AGGREGATOR_BLIND_DEDUP_MS)
                        )
                    )
            } else {
                merchantMatches || incomingGeneric || (rec.upgradedToTransfer && rec.isBankTransferLike && isBankTransferLike)
            }
        }
        if (duplicateSameType) return null

        // 3) 자동 출금↔입금 쌍 매칭 (90초 동일 금액 은행 출금+입금 → 1건의 '이체'로 통합)
        if (isBankTransferLike) {
            val oppositeType = if (txType == "income") "expense" else "income"
            val paired = recentRecords.lastOrNull { rec ->
                rec.isBankTransferLike &&
                    !rec.upgradedToTransfer &&
                    rec.type == oppositeType &&
                    rec.amount == amount &&
                    abs(now - rec.timestamp) <= PAIR_MERGE_WINDOW_MS
            }
            if (paired != null) {
                paired.upgradedToTransfer = true
                val pairMerchant = buildPairMerchantLabel(
                    fromBank = if (paired.type == "expense") paired.bankName else bankName,
                    toBank = if (paired.type == "income") paired.bankName else bankName
                )
                val category = "계좌이동·충전"
                val (pushTitle, pushBody) = formatPushBanner("transfer", pairMerchant, amount, category, 0, false)
                // 후속 3차 미러 알림(토스/SMS 등)의 중복 유입 차단을 위해 원본 방향 흔적과 이체 레코드를 함께 기록
                recentRecords.add(
                    RecentRecord(
                        eventId = paired.eventId,
                        notificationId = paired.notificationId,
                        packageName = raw.packageName,
                        type = txType,
                        amount = amount,
                        normMerchant = normMerchant,
                        bankName = bankName,
                        isCardApproval = false,
                        isCheckCardWithdrawal = false,
                        isBankTransferLike = true,
                        isAggregator = false,
                        timestamp = now,
                        upgradedToTransfer = true
                    )
                )
                recentRecords.add(
                    RecentRecord(
                        eventId = paired.eventId,
                        notificationId = paired.notificationId,
                        packageName = raw.packageName,
                        type = "transfer",
                        amount = amount,
                        normMerchant = normalizeMerchantKey(pairMerchant),
                        bankName = bankName,
                        isCardApproval = false,
                        isCheckCardWithdrawal = false,
                        isBankTransferLike = true,
                        isAggregator = false,
                        timestamp = now,
                        upgradedToTransfer = true
                    )
                )
                return ProcessedEvent(
                    eventId = paired.eventId,
                    notificationId = paired.notificationId,
                    type = "transfer",
                    merchant = pairMerchant,
                    amount = amount,
                    category = category,
                    installments = 0,
                    timestamp = now,
                    isRecharge = false,
                    replaceEventId = paired.eventId,
                    pushTitle = pushTitle,
                    pushBody = pushBody
                )
            }
        }

        // 4) 일반 지출 또는 수입 기록
        val eventId = nextEventId(now)
        val notifId = nextNotifId()
        val category = guessCategory(merchant, txType)
        val (pushTitle, pushBody) = formatPushBanner(txType, merchant, amount, category, installments, false)
        recentRecords.add(
            RecentRecord(
                eventId = eventId,
                notificationId = notifId,
                packageName = raw.packageName,
                type = txType,
                amount = amount,
                normMerchant = normMerchant,
                bankName = bankName,
                isCardApproval = isCardApproval,
                isCheckCardWithdrawal = isCheckCardWithdrawal,
                isBankTransferLike = isBankTransferLike,
                isAggregator = isAggregator,
                timestamp = now
            )
        )
        return ProcessedEvent(
            eventId = eventId,
            notificationId = notifId,
            type = txType,
            merchant = merchant,
            amount = amount,
            category = category,
            installments = installments,
            timestamp = now,
            isRecharge = false,
            replaceEventId = "",
            pushTitle = pushTitle,
            pushBody = pushBody
        )
    }

    fun mergePendingEvents(existing: List<ProcessedEvent>, incoming: ProcessedEvent): List<ProcessedEvent> {
        val out = existing.toMutableList()
        if (incoming.replaceEventId.isNotEmpty()) {
            val idx = out.indexOfFirst { it.eventId == incoming.replaceEventId }
            if (idx >= 0) {
                out[idx] = incoming.copy(replaceEventId = "")
                return out
            }
        }
        out.add(incoming)
        return out
    }

    fun formatPushBanner(
        type: String,
        merchant: String,
        amount: Int,
        category: String,
        installments: Int,
        isRecharge: Boolean
    ): Pair<String, String> {
        val amtText = String.format(Locale.KOREA, "%,d원", amount)
        return when (type) {
            "transfer" -> {
                val title = if (isRecharge) "$amtText 페이 충전" else "$amtText 내 계좌 이동"
                val body = "$merchant · 예산 제외"
                title to body
            }
            "income" -> {
                "$amtText 입금" to "$merchant · $category"
            }
            else -> {
                val title = if (installments >= 2) "$amtText 결제 · ${installments}개월 할부" else "$amtText 결제"
                val body = "$merchant · $category"
                title to body
            }
        }
    }

    fun extractMerchant(body: String, title: String, type: String, combined: String = "$title $body"): String {
        val skipTokens = setOf(
            "승인", "결제", "출금", "입금", "일시불", "할부", "잔액", "누적", "체크", "신용",
            "카드", "사용", "완료", "해외", "국내", "계좌", "송금", "이체",
            "체크카드출금", "신용카드출금", "카드대금출금", "카드출금",
            "오픈뱅킹출금", "오픈뱅킹입금", "펌뱅킹출금", "펌뱅킹입금",
            "전자금융입금", "전자금융출금", "FBS출금", "FBS입금", "CMS출금", "CMS입금",
            "타행이체", "타행입금", "타행출금", "당행이체", "계좌이체", "자동이체",
            "스마트이체", "간편이체", "모바일입금", "모바일출금", "인터넷입금", "인터넷출금",
            "ATM입금", "ATM출금", "CD입금", "CD출금", "급여입금", "예금입금", "예금출금"
        )

        // 토스 등 "KB국민체크 | (주)발트페이먼츠(일시불)" 파이프 구분 형식 우선 추출
        val pipeParts = body.split("|").map { it.trim() }.filter { it.isNotEmpty() }
        if (pipeParts.size >= 2) {
            val rightCleaned = cleanMerchantSegment(pipeParts.last())
            if (rightCleaned.length >= 2 && !Regex("""^[\d\s,.\-:/()*]+$""").matches(rightCleaned)) {
                return rightCleaned.take(28)
            }
        }

        val lines = body.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        val lineCandidate = lines
            .map { cleanMerchantSegment(it) }
            .firstOrNull { l ->
                l.length in 2..28 &&
                    !Regex("""^[\d\s,.\-:/()*]+$""").matches(l) &&
                    skipTokens.none { l == it }
            }
        if (!lineCandidate.isNullOrBlank()) return lineCandidate.take(28)

        val tokenCandidate = cleanMerchantSegment(body)
            .split(Regex("""\s+"""))
            .filter { tok ->
                tok.length >= 2 &&
                    !Regex("""^[\d,.\-:/()*]+$""").matches(tok) &&
                    skipTokens.none { tok == it }
            }
            .lastOrNull()

        return (tokenCandidate ?: cleanMerchantSegment(title).take(20))
            .ifBlank {
                when (type) {
                    "income" -> "계좌 입금"
                    "transfer" -> "내 계좌 이동"
                    else -> "카드 결제"
                }
            }
            .take(28)
    }

    private fun cleanMerchantSegment(raw: String): String {
        val base = raw
            .replace(Regex("""\[[^]]*]"""), " ")
            .replace(ACCOUNT_MASK_REGEX, " ")
            .replace(Regex("""(?:누적|잔액|이용가능|한도)\s*[:：]?\s*[0-9,]+\s*원?"""), " ")
            .replace(AMOUNT_REGEX, " ")
            .replace(INSTALLMENT_REGEX, " ")
            .replace(PAY_SUFFIX_REGEX, " ")
            .replace(Regex("""\(\d{3,4}\)"""), " ")
            .replace(CORP_PREFIX_REGEX, "")
            .replace(Regex("""\d{4}[./-]\d{1,2}[./-]\d{1,2}"""), " ")
            .replace(Regex("""\d{1,2}/\d{1,2}"""), " ")
            .replace(Regex("""\d{1,2}:\d{2}(?::\d{2})?"""), " ")
            .replace(Regex("""\d{4}\*+\d*|\*+\d{3,4}"""), " ")
            .replace(Regex("""(?:체크|신용)?\s*\d{4}(?=\s|$)"""), " ")
            .replace(Regex("""[가-힣]\*[가-힣]?님?"""), " ")
            .replace(BANK_TX_JARGON_REGEX, " ")
            .replace(CONVERSATIONAL_TX_REGEX, " ")
            .replace(Regex("""(?:신한|국민|KB|삼성|현대|롯데|하나|우리|농협|NH|기업|IBK|토스|카카오|네이버|케이뱅크)(?:카드|체크|뱅크|은행|캐피탈|저축은행|월렛머니|월렛)"""), " ")
            .replace(Regex("""(?<=^|\s)(?:KB|NH|IBK|신한|국민|삼성|현대|롯데|하나|우리|농협|기업|토스|월렛)(?=\s|$)"""), " ")
            .replace(Regex("""(?<=^|\s)(?:승인|결제|출금|입금|사용|완료|일시불|할부|송금|이체)(?=\s|$)"""), " ")
            .replace(BARE_COMMA_AMOUNT_REGEX, " ")
            .replace(TRUNCATED_NUM_REGEX, " ")
            .replace(Regex("""(네이버|카카오|토스|당근)페이충(?=\s|$)"""), "$1페이 충전")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', '/', ':', '|', '·', '.', '!')
        val withoutPayPrefix = base
            .replace(PAY_BRAND_PREFIX_REGEX, " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', '/', ':', '|', '·')
        return if (withoutPayPrefix.length >= 2 && !Regex("""^[\d\s,.\-:/()*]+$""").matches(withoutPayPrefix)) {
            withoutPayPrefix
        } else {
            base
        }
    }

    private fun isGenericMerchant(norm: String): Boolean {
        return norm.length < 2 || norm in GENERIC_MERCHANT_KEYS
    }

    fun normalizeMerchantKey(merchant: String): String {
        return merchant
            .replace(CORP_PREFIX_REGEX, "")
            .replace(PAY_SUFFIX_REGEX, "")
            .replace(Regex("""[\s\-_.,/|()\[\]·]+"""), "")
            .lowercase(Locale.ROOT)
    }

    private fun merchantsMatch(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        val shorter = if (a.length <= b.length) a else b
        val longer = if (a.length <= b.length) b else a
        return shorter.length >= 2 && longer.contains(shorter)
    }

    private fun detectPayWalletTarget(body: String, title: String, packageName: String, isOutgoingP2P: Boolean): String? {
        val ownPayAppWallet = when (packageName) {
            "com.samsung.android.spay", "com.samsung.android.samsungpay.gear" -> "삼성월렛머니"
            "com.kakaopay.app", "com.kakao.talk" -> "카카오페이"
            "viva.republica.toss" -> "토스페이"
            "com.naverfin.payapp", "com.nhn.android.search" -> "네이버페이"
            "com.payco.android" -> "페이코"
            else -> null
        }
        val bodyTarget = PAY_WALLET_TARGETS.firstOrNull { (kw, wallet) ->
            if (!body.contains(kw, ignoreCase = true)) return@firstOrNull false
            // 페이 앱 자체의 타인 송금("카카오페이머니에서 김철수님에게 30,000원 송금")은 충전 대상이 아님
            if (isOutgoingP2P && ownPayAppWallet != null && (wallet == ownPayAppWallet || (ownPayAppWallet == "토스페이" && wallet == "토스머니"))) {
                return@firstOrNull false
            }
            true
        }?.second
        if (bodyTarget != null) return bodyTarget
        val dynamicBody = findDynamicPayWallet(body, ownPayAppWallet, isOutgoingP2P)
        if (dynamicBody != null) return dynamicBody
        if (ownPayAppWallet == null) {
            val titleTarget = PAY_WALLET_TARGETS.firstOrNull { (kw, _) -> title.contains(kw, ignoreCase = true) }?.second
            if (titleTarget != null) return titleTarget
            return findDynamicPayWallet(title, null, isOutgoingP2P)
        }
        return null
    }

    private fun findDynamicPayWallet(text: String, ownPayAppWallet: String?, isOutgoingP2P: Boolean): String? {
        for (match in DYNAMIC_PAY_WALLET_REGEX.findAll(text)) {
            val cand = match.groupValues[1].trim()
            if (cand.length < 3) continue
            if (NON_WALLET_SUFFIXES.any { cand.endsWith(it, ignoreCase = true) }) continue
            if (isOutgoingP2P && ownPayAppWallet != null && (cand.contains(ownPayAppWallet, ignoreCase = true) || ownPayAppWallet.contains(cand, ignoreCase = true))) {
                continue
            }
            return cand
        }
        return null
    }

    private fun inferPayNameFromPackage(packageName: String): String {
        return when (packageName) {
            "com.samsung.android.spay", "com.samsung.android.samsungpay.gear" -> "삼성월렛머니"
            "com.kakaopay.app", "com.kakao.talk" -> "카카오페이"
            "viva.republica.toss" -> "토스페이"
            "com.naverfin.payapp", "com.nhn.android.search" -> "네이버페이"
            "com.payco.android" -> "페이코"
            "com.lotte.lpay" -> "엘페이"
            "com.ssg.serviceapp.android.egiftcertificate" -> "SSG페이"
            else -> ""
        }
    }

    private fun inferBankName(packageName: String, title: String): String {
        val byTitle = when {
            title.contains("토스뱅크") -> "토스뱅크"
            title.contains("카카오뱅크") -> "카카오뱅크"
            title.contains("케이뱅크") -> "케이뱅크"
            title.contains("국민") || title.contains("KB", ignoreCase = true) -> "KB국민은행"
            title.contains("신한") -> "신한은행"
            title.contains("우리") -> "우리은행"
            title.contains("하나") -> "하나은행"
            title.contains("농협") || title.contains("NH", ignoreCase = true) -> "NH농협"
            title.contains("기업") || title.contains("IBK", ignoreCase = true) -> "IBK기업은행"
            else -> ""
        }
        if (byTitle.isNotEmpty()) return byTitle
        return BANK_NAME_BY_PACKAGE[packageName].orEmpty()
    }

    private fun buildPairMerchantLabel(fromBank: String, toBank: String): String {
        return when {
            fromBank.isNotEmpty() && toBank.isNotEmpty() && fromBank != toBank -> "$fromBank → $toBank"
            fromBank.isNotEmpty() -> "$fromBank 계좌 이동"
            toBank.isNotEmpty() -> "$toBank 계좌 이동"
            else -> "내 계좌 이동"
        }
    }

    private fun guessCategory(merchant: String, type: String): String {
        if (type == "transfer") return "계좌이동·충전"
        if (type == "income") {
            return if (merchant.contains("급여") || merchant.contains("월급") || merchant.contains("정산")) "급여·정산" else "부수입"
        }
        return when {
            merchant.contains("스타벅스") || merchant.contains("투썸") || merchant.contains("메가") || merchant.contains("이디야") || merchant.contains("카페") || merchant.contains("커피") -> "카페·간식"
            merchant.contains("배달") || merchant.contains("요기요") || merchant.contains("쿠팡이츠") -> "배달·야식"
            merchant.contains("택시") || merchant.contains("카카오T") || merchant.contains("코레일") || merchant.contains("교통") || merchant.contains("주유") -> "교통·택시"
            merchant.contains("넷플릭스") || merchant.contains("유튜브") || merchant.contains("통신") || merchant.contains("SKT") || merchant.contains("KT") || merchant.contains("LGU") || merchant.contains("쿠팡와우") || merchant.contains("월회비") || merchant.contains("멤버십") -> "구독·고정비"
            merchant.contains("올리브영") || merchant.contains("다이소") || merchant.contains("쿠팡") || merchant.contains("마트") || merchant.contains("이마트") || merchant.contains("GS25") || merchant.contains("CU") -> "생활용품"
            merchant.contains("약국") || merchant.contains("병원") || merchant.contains("의원") -> "의료·건강"
            else -> "식비"
        }
    }

    private fun pruneExpired(now: Long) {
        recentRecords.removeAll { abs(now - it.timestamp) > PAIR_MERGE_WINDOW_MS }
    }

    private fun nextEventId(now: Long): String = "ev-${now}-${seq.incrementAndGet()}"

    private fun nextNotifId(): Int = 2000 + (seq.incrementAndGet() % 7000)
}
