package ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable

/**
 * 是否处于深色主题。
 *
 * 上游示例依赖它自己的 LocalColorMode，这里简化为跟随系统设置，
 * 行为与示例在「跟随系统」模式下一致。
 */
@Composable
fun isInDarkTheme(): Boolean = isSystemInDarkTheme()
