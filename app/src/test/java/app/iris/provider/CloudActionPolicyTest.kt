package app.iris.provider

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.stypox.dicio.iris.provider.CloudActionPolicy

class CloudActionPolicyTest : StringSpec({
    "cloud proposal needs the same confident local decision" {
        CloudActionPolicy.accepts("alarm_set","alarm_set",0.95f) shouldBe true
        CloudActionPolicy.accepts("alarm_set","open_app",0.99f) shouldBe false
        CloudActionPolicy.accepts("alarm_set","alarm_set",0.69f) shouldBe false
        CloudActionPolicy.accepts("alarm_set","alarm_set",Float.NaN) shouldBe false
        CloudActionPolicy.accepts("shell","shell",1f) shouldBe false
        CloudActionPolicy.accepts("op_confirm","op_confirm",1f) shouldBe false
    }
    "a proposal cannot be confirmed after switching provider and back or changing its credentials" {
        CloudActionPolicy.confirmable(100,200,4,4) shouldBe true
        CloudActionPolicy.confirmable(100,200,4,6) shouldBe false
    }
    "confirmations expire and do not survive backwards or invalid clocks" {
        CloudActionPolicy.fresh(100,300100) shouldBe true
        CloudActionPolicy.fresh(100,300101) shouldBe false
        CloudActionPolicy.fresh(100,99) shouldBe false
        CloudActionPolicy.fresh(-1,0) shouldBe false
    }
})
