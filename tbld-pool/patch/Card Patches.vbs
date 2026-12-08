' Double-click to open the card patch app (starts it hidden if it is not running, then opens the page).
Set sh = CreateObject("WScript.Shell")
here = CreateObject("Scripting.FileSystemObject").GetParentFolderName(WScript.ScriptFullName)
sh.Run "cmd /c node """ & here & "\patch.mjs"" review", 0, False
