package org.fossify.phone.activities

import android.os.Bundle
import org.fossify.commons.activities.BaseSimpleActivity
import org.fossify.phone.R

open class SimpleActivity : BaseSimpleActivity() {
    /*
     * Fossify Connect: a biblioteca Fossify Commons mostra, em BaseSimpleActivity.onCreate, um
     * aviso em inglês ("You are using a fake version of the app") a qualquer app cujo pacote não
     * comece por "org.fossify.", ao acaso e sempre que o contador de arranques é múltiplo de 100
     * (no modo simplificado fica em 0). O botão OK abre a loja. Isto aparecia ao idoso por cima do
     * ecrã de chamada e do marcador. Durante essa chamada base, e só aí, devolve-se o pacote
     * original. Fora dela, getPackageName() devolve sempre o pacote real da app.
     */
    private var duringBaseCreate = false

    override fun onCreate(savedInstanceState: Bundle?) {
        duringBaseCreate = true
        try {
            super.onCreate(savedInstanceState)
        } finally {
            duringBaseCreate = false
        }
    }

    override fun getPackageName(): String =
        if (duringBaseCreate) UPSTREAM_PACKAGE else super.getPackageName()

    private companion object {
        const val UPSTREAM_PACKAGE = "org.fossify.phone"
    }

    override fun getAppIconIDs() = arrayListOf(
        R.mipmap.ic_launcher_red,
        R.mipmap.ic_launcher_pink,
        R.mipmap.ic_launcher_purple,
        R.mipmap.ic_launcher_deep_purple,
        R.mipmap.ic_launcher_indigo,
        R.mipmap.ic_launcher_blue,
        R.mipmap.ic_launcher_light_blue,
        R.mipmap.ic_launcher_cyan,
        R.mipmap.ic_launcher_teal,
        R.mipmap.ic_launcher,
        R.mipmap.ic_launcher_light_green,
        R.mipmap.ic_launcher_lime,
        R.mipmap.ic_launcher_yellow,
        R.mipmap.ic_launcher_amber,
        R.mipmap.ic_launcher_orange,
        R.mipmap.ic_launcher_deep_orange,
        R.mipmap.ic_launcher_brown,
        R.mipmap.ic_launcher_blue_grey,
        R.mipmap.ic_launcher_grey_black
    )

    override fun getAppLauncherName() = getString(R.string.app_launcher_name)

    override fun getRepositoryName() = "Phone"
}
