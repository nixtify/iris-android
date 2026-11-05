package app.iris

import app.iris.lumo.ForegroundHosts
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class ForegroundHostsTest : StringSpec({
    "only the first visible host resumes cloud processing" {
        val hosts=ForegroundHosts();hosts.start("main") shouldBe true;hosts.start("overlay") shouldBe false
    }
    "closing the overlay does not pause a still visible main activity" {
        val hosts=ForegroundHosts();hosts.start("main");hosts.start("overlay")
        hosts.stop("overlay") shouldBe false;hosts.stop("main") shouldBe true
    }
    "duplicate starts and unknown stops do not unbalance visibility" {
        val hosts=ForegroundHosts();hosts.start("main");hosts.start("main") shouldBe false
        hosts.stop("unknown") shouldBe false;hosts.stop("main") shouldBe true
    }
    "after all hosts stop a later gesture can resume processing" {
        val hosts=ForegroundHosts();hosts.start("overlay");hosts.stop("overlay") shouldBe true
        hosts.start("overlay-again") shouldBe true
    }
})
