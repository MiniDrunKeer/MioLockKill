package mio.lock.kill.core.aianalyze.apk

import org.jf.dexlib2.iface.ClassDef
import org.jf.dexlib2.iface.Method
import org.jf.dexlib2.iface.instruction.Instruction
import org.jf.dexlib2.iface.instruction.ReferenceInstruction
import org.jf.dexlib2.iface.instruction.formats.*
import org.jf.dexlib2.iface.reference.FieldReference
import org.jf.dexlib2.iface.reference.MethodReference
import org.jf.dexlib2.iface.reference.StringReference
import org.jf.dexlib2.iface.reference.TypeReference

/**
 * 不依赖 baksmali 二进制，直接用 dexlib2 的 ClassDef 输出简化 smali。
 * 覆盖 AI 分析常用场景：方法签名、字符串、调用指令、字段访问。
 */
class SmaliProvider(private val cache: DexCache) {

    fun getSmali(javaOrSmaliName: String): String? {
        val smaliName = if (javaOrSmaliName.startsWith("L") && javaOrSmaliName.endsWith(";")) {
            javaOrSmaliName
        } else {
            DexCache.toSmaliName(javaOrSmaliName)
        }
        val cls = cache.getClass(smaliName) ?: return null
        return emit(cls)
    }

    private fun emit(cls: ClassDef): String {
        val sb = StringBuilder()

        // class 头
        sb.append(".class ")
        if (cls.accessFlags and 0x1 != 0) sb.append("public ")
        if (cls.accessFlags and 0x400 != 0) sb.append("abstract ")
        if (cls.accessFlags and 0x200 != 0) sb.append("interface ")
        if (cls.accessFlags and 0x10 != 0) sb.append("final ")
        sb.append(cls.type).append('\n')

        sb.append(".super ").append(cls.superclass ?: "Ljava/lang/Object;").append('\n')

        cls.interfaces.forEach {
            sb.append(".implements ").append(it).append('\n')
        }

        if (cls.sourceFile != null) {
            sb.append(".source \"").append(cls.sourceFile).append("\"\n")
        }

        // fields
        cls.fields.forEach { f ->
            sb.append('\n')
            sb.append(".field ")
            if (f.accessFlags and 0x1 != 0) sb.append("public ")
            if (f.accessFlags and 0x2 != 0) sb.append("private ")
            if (f.accessFlags and 0x4 != 0) sb.append("protected ")
            if (f.accessFlags and 0x8 != 0) sb.append("static ")
            if (f.accessFlags and 0x10 != 0) sb.append("final ")
            sb.append(f.name).append(':').append(f.type)
            if (f.initialValue != null) {
                sb.append(" = ").append(f.initialValue.toString())
            }
            sb.append('\n')
        }

        // methods
        cls.methods.forEach { m ->
            sb.append('\n')
            emitMethod(sb, m)
        }

        return sb.toString()
    }

    private fun emitMethod(sb: StringBuilder, m: Method) {
        sb.append(".method ")
        if (m.accessFlags and 0x1 != 0) sb.append("public ")
        if (m.accessFlags and 0x2 != 0) sb.append("private ")
        if (m.accessFlags and 0x4 != 0) sb.append("protected ")
        if (m.accessFlags and 0x8 != 0) sb.append("static ")
        if (m.accessFlags and 0x10 != 0) sb.append("final ")
        if (m.accessFlags and 0x20 != 0) sb.append("synchronized ")
        if (m.accessFlags and 0x100 != 0) sb.append("native ")
        if (m.accessFlags and 0x400 != 0) sb.append("abstract ")
        sb.append(m.name)
        sb.append(m.parameterTypes.joinToString("(", ")") { it })
        sb.append(m.returnType).append('\n')
        sb.append(m.returnType).append('\n')

        val impl = m.implementation
        if (impl == null) {
            sb.append(".end method\n")
            return
        }

        sb.append("    .registers ").append(impl.registerCount).append('\n')

        for (inst in impl.instructions) {
            sb.append("    ").append(formatInstruction(inst)).append('\n')
        }

        sb.append(".end method\n")
    }

    private fun formatInstruction(inst: Instruction): String {
        return when (inst) {
            is Instruction10x -> "nop"
            is Instruction11n -> "${op(inst.opcode.name)} v${inst.registerA}, #${inst.narrowLiteral}"
            is Instruction11x -> "${op(inst.opcode.name)} v${inst.registerA}"
            is Instruction12x -> "${op(inst.opcode.name)} v${inst.registerA}, v${inst.registerB}"
            is Instruction21c -> {
                val ref = (inst as ReferenceInstruction).reference
                "${op(inst.opcode.name)} v${inst.registerA}, ${refText(ref)}"
            }
            is Instruction22c -> {
                val ref = (inst as ReferenceInstruction).reference
                "${op(inst.opcode.name)} v${inst.registerA}, v${inst.registerB}, ${refText(ref)}"
            }
            is Instruction35c -> {
                val ref = (inst as ReferenceInstruction).reference
                "${op(inst.opcode.name)} {v${inst.registerC}, v${inst.registerD}, v${inst.registerE}}, ${refText(ref)}"
            }
            is Instruction3rc -> {
                val ref = (inst as ReferenceInstruction).reference
                "${op(inst.opcode.name)} {v${inst.startRegister} .. v${inst.startRegister + inst.registerCount - 1}}, ${refText(ref)}"
            }
            is Instruction21s -> "${op(inst.opcode.name)} v${inst.registerA}, #${inst.narrowLiteral}"
            is Instruction31i -> "${op(inst.opcode.name)} v${inst.registerA}, #${inst.narrowLiteral}"
            is Instruction51l -> "${op(inst.opcode.name)} v${inst.registerA}, #${inst.wideLiteral}"
            is Instruction22s -> "${op(inst.opcode.name)} v${inst.registerA}, v${inst.registerB}, #${inst.narrowLiteral}"
            is Instruction22t -> "${op(inst.opcode.name)} v${inst.registerA}, v${inst.registerB}, :${inst.codeOffset}"
            is Instruction10t -> "${op(inst.opcode.name)} :${inst.codeOffset}"
            is Instruction20t -> "${op(inst.opcode.name)} :${inst.codeOffset}"
            is Instruction30t -> "${op(inst.opcode.name)} :${inst.codeOffset}"
            is Instruction31t -> "${op(inst.opcode.name)} v${inst.registerA}, :${inst.codeOffset}"
            is Instruction23x -> "${op(inst.opcode.name)} v${inst.registerA}, v${inst.registerB}, v${inst.registerC}"
            else -> op(inst.opcode.name)
        }
    }

    private fun op(name: String): String = name.lowercase()

    private fun refText(ref: Any?): String = when (ref) {
        is StringReference -> "\"${ref.string.replace("\"", "\\\"")}\""
        is TypeReference -> ref.type
        is FieldReference -> "${ref.definingClass}->${ref.name}:${ref.type}"
        is MethodReference -> "${ref.definingClass}->${ref.name}${ref.parameterTypes.joinToString("(", ")")}${ref.returnType}"
        else -> ref?.toString() ?: "null"
    }
}
