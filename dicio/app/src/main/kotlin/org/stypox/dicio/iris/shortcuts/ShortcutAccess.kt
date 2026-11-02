package org.stypox.dicio.iris.shortcuts

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.XmlResourceParser
import androidx.core.net.toUri

/** Only public static shortcut metadata/legacy CREATE_SHORTCUT results, never another app's database. */
object ShortcutAccess {
    data class App(val name: String,val packageName: String)
    data class Shortcut(val label: String,val intentUri: String,val packageName: String)
    fun apps(context: Context): List<App> = context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
        .filter { it.activityInfo.exported }.map { App(it.loadLabel(context.packageManager).toString(),it.activityInfo.packageName) }
        .distinctBy { it.packageName }.sortedBy { it.name.lowercase() }
    fun sanitize(context: Context,raw: Intent,owner: String): Intent? {
        if(raw.action in setOf(Intent.ACTION_CALL,Intent.ACTION_SEND,Intent.ACTION_SENDTO,Intent.ACTION_DELETE,Intent.ACTION_INSTALL_PACKAGE,Intent.ACTION_UNINSTALL_PACKAGE))return null
        if(raw.selector!=null || raw.clipData!=null || raw.data?.scheme in setOf("javascript","intent","file","tel","sms","smsto","mailto","package"))return null
        val clean=Intent(raw.action ?: Intent.ACTION_VIEW).setData(raw.data).setPackage(owner)
        raw.component?.let { if(it.packageName!=owner)return null else clean.component=it }
        raw.categories?.forEach { clean.addCategory(it) }
        val extras=raw.extras
        if(extras!=null) {
            if(extras.keySet().size>20)return null
            for(key in extras.keySet()) {
                if(key.length>100)return null
                when(val value=extras.get(key)) {
                    is String -> { if(value.length>1000)return null;clean.putExtra(key,value) }
                    is Long -> clean.putExtra(key,value)
                    is Int -> clean.putExtra(key,value)
                    is Boolean -> clean.putExtra(key,value)
                    else -> return null
                }
            }
        }
        val resolved=context.packageManager.resolveActivity(clean,0)?.activityInfo ?: return null
        if(!resolved.exported || resolved.packageName!=owner)return null
        clean.component=ComponentName(resolved.packageName,resolved.name)
        clean.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return clean.takeIf { it.toUri(Intent.URI_INTENT_SCHEME).length<=8192 }
    }
    fun staticShortcuts(context: Context,owner: String): List<Shortcut> {
        val result=mutableListOf<Shortcut>();val pm=context.packageManager
        val resources=runCatching { pm.getResourcesForApplication(owner) }.getOrNull() ?: return result
        val activities=pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(owner),PackageManager.GET_META_DATA)
        val ns="http://schemas.android.com/apk/res/android"
        for(activity in activities) {
            val xmlId=activity.activityInfo.metaData?.getInt("android.app.shortcuts") ?: 0
            if(xmlId==0)continue
            runCatching { resources.getXml(xmlId).use { parser ->
                var label="";var enabled=true;var target: Intent?=null
                fun value(key: String): String? {
                    val id=parser.getAttributeResourceValue(ns,key,0)
                    return if(id!=0)runCatching { resources.getString(id) }.getOrNull() else parser.getAttributeValue(ns,key)
                }
                while(parser.eventType!=XmlResourceParser.END_DOCUMENT && result.size<30) {
                    if(parser.eventType==XmlResourceParser.START_TAG) when(parser.name) {
                        "shortcut" -> { label=value("shortcutShortLabel").orEmpty();enabled=parser.getAttributeBooleanValue(ns,"enabled",true);target=null }
                        "intent" -> {
                            val intent=Intent(value("action") ?: Intent.ACTION_VIEW).setPackage(owner)
                            value("targetClass")?.let { cls -> intent.component=ComponentName(owner,if(cls.startsWith('.'))owner+cls else cls) }
                            value("data")?.let { intent.data=it.toUri() };target=intent
                        }
                        "extra" -> { val key=value("name");val v=value("value");if(key!=null && v!=null)target?.putExtra(key,v) }
                    }
                    if(parser.eventType==XmlResourceParser.END_TAG && parser.name=="shortcut" && enabled && label.isNotBlank()) {
                        target?.let { sanitize(context,it,owner) }?.let { result.add(Shortcut(label,it.toUri(Intent.URI_INTENT_SCHEME),owner)) }
                    }
                    parser.next()
                }
            } }
        }
        return result.distinctBy { it.intentUri }
    }
}
