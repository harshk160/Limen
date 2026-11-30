package io.github.harshk160.limen.util.alert

import java.awt.Toolkit

class DesktopNewOrderAlert : NewOrderAlert {
    override fun play() {
        runCatching {
            Toolkit.getDefaultToolkit().beep()
        }
    }
}
