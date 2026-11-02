package org.stypox.dicio.iris.shortcuts

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class UserActionTest : StringSpec({
    val action=UserAction("1","Manga weiterlesen",listOf("Manga weiterlesen","meine Mangas weiterlesen"),UserActionType.OPEN_APP,"org.example.reader",confirm=false)
    "user actions round-trip as validated data only" { UserAction.parse(action.json()) shouldBe action;action.valid() shouldBe true }
    "exact and polite custom phrases work without inventing a new action" {
        UserActionMatcher.match("Ich möchte meine Mangas weiterlesen",listOf(action))!!.action shouldBe action
        UserActionMatcher.match("Führe Aktion Manga weiterlesen aus",listOf(action))!!.approximate shouldBe false
        UserActionMatcher.match("Führe die Aktion Manga weiterlesen aus",listOf(action))!!.approximate shouldBe false
    }
    "a minor phrase typo is marked approximate and tied actions are rejected" {
        UserActionMatcher.match("Manga weiterlseen",listOf(action))!!.approximate shouldBe true
        UserActionMatcher.match("Manga weiterlesen",listOf(action,action.copy(id="2"))) shouldBe null
    }
    "invalid packages and executable web schemes cannot be stored as ordinary actions" {
        action.copy(target="org.example; shell").valid() shouldBe false
        action.copy(type=UserActionType.OPEN_URL,target="javascript:run()").valid() shouldBe false
        action.copy(type=UserActionType.OPEN_URL,target="https://example.org").valid() shouldBe true
    }
})
