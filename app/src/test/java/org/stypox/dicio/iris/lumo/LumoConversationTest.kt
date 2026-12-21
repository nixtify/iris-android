package org.stypox.dicio.iris.lumo

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class LumoConversationTest : StringSpec({
    "every actual message including setup tests and repairs counts toward context maintenance" {
        val state=LumoConversationState();repeat(19){state.sent()};state.needsFreshChat() shouldBe false;state.sent();state.needsFreshChat() shouldBe true
    }
    "reservation avoids crossing the context boundary during a repair or bootstrap" {
        val state=LumoConversationState();repeat(18){state.sent()};state.needsFreshChat(3) shouldBe true
    }
    "new conversations never clear the provider quota block" {
        val state=LumoConversationState();state.sent();state.prepared("rules","context");state.hitLimit();state.freshChat()
        state.sent shouldBe 0;state.limitBlocked shouldBe true;state.ready("rules","context") shouldBe false
    }
    "an explicit retry only permits a new provider check without resetting counters" {
        val state=LumoConversationState();state.sent();state.hitLimit();state.userRetry();state.limitBlocked shouldBe false;state.sent shouldBe 1
    }
    "rules are reused only for their exact configuration and browser context" {
        val state=LumoConversationState();state.prepared("de:weather","owned")
        state.ready("de:weather","owned") shouldBe true
        state.ready("en:weather","owned") shouldBe false
        state.ready("de:weather","other") shouldBe false
        state.ready("de:weather","") shouldBe false
    }
    "invalidating rules preserves both usage count and quota state" {
        val state=LumoConversationState();state.sent();state.hitLimit();state.prepared("x","y");state.invalidate()
        state.sent shouldBe 1;state.limitBlocked shouldBe true;state.ready("x","y") shouldBe false
    }
    "a stored provider limit survives web data cleanup and the same day" {
        val day=java.time.LocalDate.parse("2026-11-03")
        val state=LumoConversationState();state.hitLimit(day);state.freshChat()
        state.retryOnLaterDay(day) shouldBe false;state.limitBlocked shouldBe true
    }
    "the next day permits one real provider check rather than assuming quota recovery" {
        val state=LumoConversationState();state.restoreLimit("2026-11-03")
        state.retryOnLaterDay(java.time.LocalDate.parse("2026-11-04")) shouldBe true
        state.limitBlocked shouldBe false
        state.hitLimit(java.time.LocalDate.parse("2026-11-04"))
        state.retryOnLaterDay(java.time.LocalDate.parse("2026-11-04")) shouldBe false
    }
    "clock rollback cannot prematurely release a remembered limit" {
        val state=LumoConversationState();state.restoreLimit("2026-11-03")
        state.retryOnLaterDay(java.time.LocalDate.parse("2026-11-02")) shouldBe false
    }
    "malformed persisted dates do not fabricate provider limit state" {
        val state=LumoConversationState();state.restoreLimit("not a date");state.limitBlocked shouldBe false
    }
    "restoring a recorded limit retains its original day" {
        val state=LumoConversationState();state.restoreLimit("2026-11-03")
        state.limitedOn shouldBe java.time.LocalDate.parse("2026-11-03")
    }
    "persisted counts conservatively survive process restart and malformed values are bounded" {
        val state=LumoConversationState();state.restoreCount(19);state.sent shouldBe 19
        state.needsFreshChat(2) shouldBe true
        state.restoreCount(-20);state.sent shouldBe 0
        state.restoreCount(999);state.sent shouldBe 20
    }
})
