#!/usr/bin/env bash
# Verificação do Fossify Connect num emulador: instala o APK, cria dados de teste, abre cada ecrã,
# tira capturas e procura erros fatais. Uso: scripts/connect-verify.sh <apk> <pasta-de-saída> <nome>
set -uo pipefail
APK="$1"; OUT="$2"; NAME="$3"
PKG=pt.familia.connect.debug
mkdir -p "$OUT"
log(){ echo ">> $*"; }
shot(){ sleep "${2:-4}"; adb exec-out screencap -p > "$OUT/$NAME-$1.png"; log "captura $1"; }

adb root >/dev/null 2>&1 || true; sleep 3; adb wait-for-device
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb logcat -c

log "instalar"
adb install -r -g "$APK" | tee "$OUT/$NAME-install.txt"

for p in READ_CONTACTS WRITE_CONTACTS READ_CALL_LOG WRITE_CALL_LOG CALL_PHONE CAMERA RECORD_AUDIO POST_NOTIFICATIONS SEND_SMS; do
  adb shell pm grant $PKG android.permission.$p 2>/dev/null || true
done
adb shell cmd role add-role-holder android.app.role.DIALER $PKG 2>&1 | tail -1 || true

log "contactos de teste (favoritos)"
add_contact(){
  adb shell content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n:
  local rid; rid=$(adb shell content query --uri content://com.android.contacts/raw_contacts --projection _id | tail -1 | sed -E 's/.*_id=([0-9]+).*/\1/')
  # O nome tem espaços: vai entre aspas simples dentro do comando do adb shell.
  adb shell "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$rid \
    --bind mimetype:s:vnd.android.cursor.item/name --bind 'data1:s:$1'"
  adb shell content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$rid \
    --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind "data1:s:$2" --bind data2:i:2
}
add_contact "Ana Silva" "+351912345018"
add_contact "Rui Costa" "+351936000441"
add_contact "João Pereira" "+351965000203"
sleep 2
adb shell content update --uri content://com.android.contacts/contacts --bind starred:i:1

log "chamada perdida da Ana"
NOW=$(( $(adb shell date +%s | tr -d '\r') * 1000 - 3600000 ))
adb shell content insert --uri content://call_log/calls --bind number:s:+351912345018 --bind type:i:3 \
  --bind date:l:$NOW --bind duration:i:0 --bind new:i:1

log "1 · ecrã inicial"
adb shell am start -W -n $PKG/org.fossify.phone.activities.SplashActivity
shot 1-inicio 6

log "2 · todos os contactos"
adb shell am start -W -n $PKG/pt.familia.connect.ui.ContactsActivity
shot 2-contactos

log "5 · configuração"
adb shell am start -W -n $PKG/pt.familia.connect.ui.CaregiverActivity
shot 5-configuracao

LOOKUP=$(adb shell content query --uri content://com.android.contacts/contacts --projection lookup:display_name \
  | grep "Ana Silva" | sed -E 's/.*lookup=([^,]+),.*/\1/' | tr -d '\r')
log "6 · configurar FaceTime (lookup=${LOOKUP:0:6}…)"
adb shell am start -W -n $PKG/pt.familia.connect.facetime.FaceTimeSetupActivity --es lookup "$LOOKUP"
shot 6-facetime

log "4 · videochamada (link de exemplo, sem rede Apple válida)"
adb shell am start -W -n $PKG/pt.familia.connect.facetime.FaceTimeCallActivity \
  --es link "'https://facetime.apple.com/join#v=1&p=exemplo&k=exemplo'" --es name "'Ana Silva'" --es lookup "$LOOKUP"
shot 4-videochamada 8
adb shell input keyevent KEYCODE_BACK

log "7 · chamada de voz recebida (rede simulada do emulador)"
adb shell am start -W -n $PKG/pt.familia.connect.ui.HomeActivity >/dev/null
adb emu gsm call 912345018
shot 7a-chamada-recebida 6
log "atender"
ACCEPT=$(adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml | tr '>' '\n' | grep 'connect_ui_call_accept' | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' | head -1)
if [ -n "$ACCEPT" ]; then set -- $ACCEPT; adb shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 )); else log "botão Atender não encontrado"; fi
shot 7b-em-chamada 6
adb emu gsm cancel 912345018
shot 7c-terminada 1
sleep 3

log "chamada de voz feita (A ligar…)"
adb shell am start -a android.intent.action.CALL -d tel:936000441 -p $PKG
shot 7d-a-ligar 6
adb emu gsm accept 936000441
shot 7e-ligada 5
adb emu gsm cancel 936000441
sleep 3

log "telefone completo (Fossify)"
adb shell am start -W -n $PKG/org.fossify.phone.activities.MainActivity
shot 7-telefone-completo 6

log "ecrã inicial depois de tudo"
adb shell am start -W -n $PKG/pt.familia.connect.ui.HomeActivity
shot 8-inicio-final

log "9 · contactos recusados (não pode entrar em ciclo; mostra o botão Permitir)"
adb shell pm revoke $PKG android.permission.READ_CONTACTS || true
adb shell pm set-permission-flags $PKG android.permission.READ_CONTACTS user-fixed 2>/dev/null || true
adb shell am start -W -n $PKG/pt.familia.connect.ui.HomeActivity
shot 9-sem-permissao 8
adb shell pm clear-permission-flags $PKG android.permission.READ_CONTACTS user-fixed 2>/dev/null || true
adb shell pm grant $PKG android.permission.READ_CONTACTS || true

adb logcat -d > "$OUT/$NAME-logcat.txt"
if grep -E "FATAL EXCEPTION|AndroidRuntime: Process: $PKG" "$OUT/$NAME-logcat.txt" > "$OUT/$NAME-erros.txt"; then
  log "ERROS FATAIS encontrados"; grep -A25 "FATAL EXCEPTION" "$OUT/$NAME-logcat.txt" | head -80
  echo FALHOU > "$OUT/$NAME-resultado.txt"
else
  log "sem erros fatais"; echo OK > "$OUT/$NAME-resultado.txt"
fi
exit 0
