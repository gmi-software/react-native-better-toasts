import { StatusBar } from 'expo-status-bar'
import { useCallback, useMemo, useRef, useState } from 'react'
import {
  Modal,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  useColorScheme,
  View,
} from 'react-native'
import {
  dismissAll,
  showLoading,
  showToast,
  toastPromise,
  updateToast,
  type ToastDismissReason,
} from 'react-native-better-toasts'

const LONG_TITLE =
  'Nie udało się zapisać zmian w Twoim planie żywieniowym na przyszły tydzień'
const LONG_MESSAGE =
  'Sprawdź połączenie z internetem i spróbuj ponownie. Jeżeli problem będzie się powtarzał, skontaktuj się z naszym dietetykiem przez czat w aplikacji lub napisz do biura obsługi klienta.'

type Demo = { label: string; testID: string; run: () => void }
type Log = (entry: string) => void

const wait = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms))

/**
 * `pace` stretches every delay and duration. End-to-end tests run with
 * pace 3: a CI simulator needs seconds to read the screen, longer than some
 * stages of these demos last at normal speed.
 */
function makeDemos(log: Log, focusInput: () => void, pace: number): Demo[] {
  // Every toast reports how it left the screen, so e2e tests can check it.
  const dismissed = (name: string) => (reason: ToastDismissReason) =>
    log(`${name}:${reason}`)
  const s = (seconds: number) => seconds * pace
  const ms = (milliseconds: number) => milliseconds * pace

  return [
    {
      label: 'Sukces',
      testID: 'success',
      run: () =>
        showToast({
          title: 'Zapisano zmiany',
          haptic: 'success',
          duration: s(3),
          onDismiss: dismissed('success'),
        }),
    },
    {
      label: 'Błąd',
      testID: 'error',
      run: () =>
        showToast({
          title: 'Coś poszło nie tak',
          message: 'Spróbuj ponownie za chwilę',
          preset: 'error',
          haptic: 'error',
          duration: s(4),
          onDismiss: dismissed('error'),
        }),
    },
    {
      label: 'Bez ikony',
      testID: 'none',
      run: () =>
        showToast({ title: 'Skopiowano kod rabatowy', preset: 'none' }),
    },
    {
      label: 'Długi tekst',
      testID: 'long',
      run: () =>
        showToast({
          title: LONG_TITLE,
          message: LONG_MESSAGE,
          preset: 'error',
          haptic: 'warning',
          duration: 8,
        }),
    },
    {
      label: 'Loading → sukces',
      testID: 'loading',
      run: () => {
        const id = showLoading({
          title: 'Zapisywanie pomiarów…',
          timeout: s(20),
        })
        setTimeout(
          () =>
            updateToast(id, {
              title: 'Pomiary zapisane',
              message: 'Wyniki znajdziesz w zakładce Postępy',
              preset: 'success',
              haptic: 'success',
              duration: s(4),
            }),
          ms(3000)
        )
      },
    },
    {
      label: 'Loading (timeout 4 s)',
      testID: 'loading-timeout',
      run: () =>
        showLoading({
          title: 'Łączenie z wagą',
          message: 'To może potrwać kilka sekund',
          timeout: s(4),
          onDismiss: dismissed('loading-timeout'),
        }),
    },
    {
      label: 'Seria 3 toastów',
      testID: 'burst',
      run: () => {
        showToast({ title: 'Pierwszy', onDismiss: dismissed('burst-1') })
        setTimeout(() => showToast({ title: 'Drugi', preset: 'none' }), 500)
        setTimeout(
          () => showToast({ title: 'Trzeci', preset: 'error', duration: s(3) }),
          1000
        )
      },
    },
    {
      label: 'Akcja „Cofnij”',
      testID: 'action',
      run: () =>
        showToast({
          title: 'Usunięto posiłek',
          message: 'Owsianka z owocami',
          preset: 'none',
          duration: s(6),
          action: { label: 'Cofnij', onPress: () => log('action:undo') },
          onDismiss: dismissed('action'),
        }),
    },
    {
      label: 'Promise → sukces',
      testID: 'promise',
      run: () => {
        toastPromise(
          wait(ms(2000)).then(() => 3),
          {
            loading: 'Zapisywanie pomiarów…',
            success: (count) => ({
              title: `Zapisano ${count} pomiary`,
              duration: s(3),
            }),
            error: 'Nie udało się zapisać',
          }
        ).then(
          () => log('promise:resolved'),
          () => log('promise:rejected')
        )
      },
    },
    {
      label: 'Promise → błąd',
      testID: 'promise-error',
      run: () => {
        toastPromise(
          wait(ms(2000)).then(() => {
            throw new Error('Brak połączenia z serwerem')
          }),
          {
            loading: 'Synchronizacja z wagą…',
            success: 'Zsynchronizowano',
            error: (error) => ({
              title: 'Synchronizacja nieudana',
              message: (error as Error).message,
              duration: s(4),
            }),
          }
        ).catch(() => log('promise-error:rejected'))
      },
    },
    {
      label: 'Postęp + Anuluj',
      testID: 'progress',
      run: () => {
        let sent = 0
        let timer: ReturnType<typeof setInterval> | undefined
        const id = showLoading({
          title: 'Wysyłanie zdjęć',
          message: '0 z 4',
          timeout: s(30),
          action: {
            label: 'Anuluj',
            onPress: () => {
              clearInterval(timer)
              log('progress:cancel')
            },
          },
          onDismiss: dismissed('progress'),
        })
        timer = setInterval(() => {
          sent += 1
          if (sent < 4) {
            updateToast(id, { message: `${sent} z 4` })
            return
          }
          clearInterval(timer)
          updateToast(id, {
            title: 'Wysłano 4 zdjęcia',
            message: undefined,
            preset: 'success',
            action: undefined,
            duration: s(3),
          })
        }, ms(900))
      },
    },
    {
      label: 'Stuknij toast',
      testID: 'press',
      run: () =>
        showToast({
          title: 'Nowa wiadomość od dietetyka',
          message: 'Stuknij, aby otworzyć czat',
          icon: { ios: 'bubble.left.fill', android: 'sym_action_chat' },
          duration: s(4),
          onPress: () => log('press:open-chat'),
          onDismiss: dismissed('press'),
        }),
    },
    {
      label: 'Na dole',
      testID: 'bottom',
      run: () =>
        showToast({
          title: 'Dodano do listy zakupów',
          message: 'Jogurt naturalny, 2 szt.',
          position: 'bottom',
          duration: s(6),
          action: { label: 'Pokaż', onPress: () => log('bottom:show') },
          onDismiss: dismissed('bottom'),
        }),
    },
    {
      label: 'Na dole z klawiaturą',
      testID: 'bottom-keyboard',
      run: () => {
        focusInput()
        setTimeout(
          () =>
            showToast({
              title: 'Notatka zapisana',
              position: 'bottom',
              duration: s(5),
            }),
          ms(700)
        )
      },
    },
    {
      label: 'Kolejka 3 toastów',
      testID: 'queue',
      run: () => {
        for (const step of [1, 2, 3]) {
          showToast({
            title: `Krok ${step} z 3`,
            preset: step === 3 ? 'success' : 'none',
            duration: s(1.5),
            queue: true,
            onDismiss: dismissed(`queue-${step}`),
          })
        }
      },
    },
    {
      label: 'Własna ikona i kolor',
      testID: 'themed',
      run: () =>
        showToast({
          title: 'Dodano do ulubionych',
          message: 'Przepis znajdziesz w zakładce Ulubione',
          icon: { ios: 'heart.fill', android: 'star_big_on' },
          tint: '#e11d48',
        }),
    },
    {
      label: 'Tło solid',
      testID: 'solid',
      run: () =>
        showToast({
          title: 'Tło bez Liquid Glass',
          message: 'material: solid',
          material: 'solid',
          preset: 'none',
        }),
    },
    { label: 'Ukryj wszystko', testID: 'dismiss', run: () => dismissAll() },
  ]
}

function DemoButtons({ items }: { items: Demo[] }) {
  return (
    <View style={styles.grid}>
      {items.map((demo) => (
        <Pressable
          key={demo.testID}
          testID={demo.testID}
          accessibilityRole="button"
          onPress={demo.run}
          style={({ pressed }) => [styles.button, pressed && styles.pressed]}
        >
          <Text style={styles.buttonText}>{demo.label}</Text>
        </Pressable>
      ))}
    </View>
  )
}

export default function App() {
  const dark = useColorScheme() === 'dark'
  const [modal, setModal] = useState(false)
  const [events, setEvents] = useState<string[]>([])
  const [testPace, setTestPace] = useState(false)
  const input = useRef<TextInput>(null)
  const theme = dark ? darkTheme : lightTheme

  const log = useCallback<Log>(
    (entry) => setEvents((previous) => [...previous, entry].slice(-4)),
    []
  )
  const demos = useMemo(
    () => makeDemos(log, () => input.current?.focus(), testPace ? 3 : 1),
    [log, testPace]
  )

  return (
    <View style={[styles.screen, theme.screen]}>
      <StatusBar style="auto" />
      <ScrollView
        contentContainerStyle={styles.content}
        keyboardShouldPersistTaps="handled"
      >
        <Text style={[styles.title, theme.text]}>Better Toasts</Text>
        <Text style={[styles.subtitle, theme.muted]}>
          {Platform.OS} · {dark ? 'ciemny' : 'jasny'} motyw
        </Text>
        <Text testID="event-log" style={[styles.log, theme.muted]}>
          {events.length ? events.join(' · ') : 'Brak zdarzeń'}
        </Text>
        <Pressable
          testID="test-pace"
          accessibilityRole="switch"
          accessibilityState={{ checked: testPace }}
          onPress={() => setTestPace((value) => !value)}
        >
          <Text style={[styles.log, theme.muted]}>
            Tempo testów (×3): {testPace ? 'wł.' : 'wył.'}
          </Text>
        </Pressable>
        <DemoButtons items={demos} />
        <TextInput
          ref={input}
          testID="input"
          placeholder="Pole tekstowe (klawiatura)"
          placeholderTextColor={dark ? '#888' : '#777'}
          style={[styles.input, theme.input]}
        />
        <Pressable
          testID="open-modal"
          accessibilityRole="button"
          onPress={() => setModal(true)}
          style={({ pressed }) => [
            styles.button,
            styles.secondary,
            pressed && styles.pressed,
          ]}
        >
          <Text style={styles.buttonText}>Otwórz natywny modal</Text>
        </Pressable>
      </ScrollView>

      <Modal
        visible={modal}
        animationType="slide"
        presentationStyle="pageSheet"
        onRequestClose={() => setModal(false)}
      >
        <View style={[styles.screen, styles.modal, theme.modal]}>
          <Text style={[styles.title, theme.text]}>Natywny modal</Text>
          <Text style={[styles.subtitle, theme.muted]}>
            Toast musi być widoczny nad tym arkuszem.
          </Text>
          <DemoButtons
            items={demos.filter((demo) =>
              [
                'success',
                'error',
                'long',
                'loading',
                'action',
                'bottom',
              ].includes(demo.testID)
            )}
          />
          <Pressable
            testID="close-modal"
            accessibilityRole="button"
            onPress={() => setModal(false)}
            style={({ pressed }) => [
              styles.button,
              styles.secondary,
              pressed && styles.pressed,
            ]}
          >
            <Text style={styles.buttonText}>Zamknij</Text>
          </Pressable>
        </View>
      </Modal>
    </View>
  )
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  content: { padding: 20, paddingTop: 100, paddingBottom: 60, gap: 12 },
  modal: { padding: 20, paddingTop: 40, gap: 12 },
  title: { fontSize: 28, fontWeight: '700' },
  subtitle: { fontSize: 15 },
  log: { fontSize: 13, marginBottom: 4 },
  grid: { flexDirection: 'row', flexWrap: 'wrap', gap: 10 },
  button: {
    backgroundColor: '#2563eb',
    paddingVertical: 12,
    paddingHorizontal: 14,
    borderRadius: 12,
  },
  secondary: { backgroundColor: '#475569', alignSelf: 'flex-start' },
  pressed: { opacity: 0.7 },
  buttonText: { color: 'white', fontSize: 15, fontWeight: '600' },
  input: {
    borderRadius: 12,
    paddingHorizontal: 14,
    paddingVertical: 12,
    fontSize: 16,
  },
})

const lightTheme = StyleSheet.create({
  screen: { backgroundColor: '#f2f2f7' },
  modal: { backgroundColor: '#ffffff' },
  text: { color: '#111' },
  muted: { color: '#555' },
  input: { backgroundColor: '#ffffff', color: '#111' },
})

const darkTheme = StyleSheet.create({
  screen: { backgroundColor: '#000000' },
  modal: { backgroundColor: '#1c1c1e' },
  text: { color: '#fff' },
  muted: { color: '#aaa' },
  input: { backgroundColor: '#1c1c1e', color: '#fff' },
})
