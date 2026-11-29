package com.phuertay.ploverlookup

import android.util.Log
import com.chaquo.python.PyException
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import java.io.File

private const val TAG = "PloverLookup"

class PythonEngine(
    private val loader: PyObject,
    private val mod: PyObject,
) : Engine {
    override val longestKey: Int = loader.callAttr("longest_key", mod).toInt()

    override fun lookup(strokes: List<String>): String? {
        return try {
            loader.callAttr("lookup", mod, strokes.toTypedArray())?.toString()
        } catch (error: PyException) {
            Log.e(TAG, "lookup $strokes", error)
            null
        }
    }

    override fun reverse(text: String): List<String> {
        val got = try {
            loader.callAttr("reverse_lookup", mod, text)
        } catch (_: PyException) {
            return emptyList()
        } ?: return emptyList()
        val rows = ArrayList<String>()
        val iterator = got.asList().iterator()
        while (iterator.hasNext()) {
            rows.add(iterator.next().toString())
        }
        return rows
    }
}

private val pythonLock = Any()

fun startPython(context: android.content.Context) {
    synchronized(pythonLock) {
        if (!Python.isStarted()) {
            Python.start(AndroidPlatform(context.applicationContext))
        }
    }
}

fun loadPythonEngine(
    context: android.content.Context,
    dir: File,
    fileName: String,
    staticParents: () -> Map<String, String>,
    liveParents: ParentMaps,
): Engine {
    startPython(context)
    val py = Python.getInstance()
    val loader = py.getModule("load_dict")
    val path = File(dir, pythonFileName(fileName))
    if (!path.isFile) throw PloverJsonException("bundle missing ${path.name}")
    val mod = loader.callAttr("load", path.absolutePath)
    if (loader.callAttr("needs_parents", mod).toBoolean()) {
        loader.callAttr("set_parents", mod, staticParents(), liveParents)
    }
    return PythonEngine(loader, mod)
}
