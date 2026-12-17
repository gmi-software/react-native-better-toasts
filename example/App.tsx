import { StatusBar } from 'expo-status-bar'
import { useState } from 'react'
import {
  Modal,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  useColorScheme,
  View,
} from 'react-native'
import {
  dismissAll,
  showLoading,
  showToast,
} from 'react-native-better-toasts'

const LONG_TITLE =
  'Nie udało się zapisać zmian w Twoim planie żywieniowym na przyszły tydzień'
const LONG_MESSAGE =
  'Sprawdź połączenie z internetem i spróbuj ponownie. Jeżeli problem będzie się powtarzał, skontaktuj się z naszym dietetykiem przez czat w aplikacji lub napisz do biura obsługi klienta.'

type Demo = { label: string; testID: string; run: () => void }

const demos: Demo[] = [
  {
    label: 'Sukces',
    testID: 'success',
    run: () => showToast({ title: 'Zapisano zmiany', haptic: 'success' }),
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
      }),
  },
  {
    label: 'Bez ikony',
    testID: 'none',
    run: () => showToast({ title: 'Skopiowano kod rabatowy', preset: 'none' }),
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
      showLoading({ title: 'Zapisywanie pomiarów…', timeout: 20 })
      setTimeout(
        () =>
          showToast({
            title: 'Pomiary zapisane',
            message: 'Wyniki znajdziesz w zakładce Postępy',
            haptic: 'success',
          }),
        3000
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
        timeout: 4,
      }),
  },
  {
    label: 'Seria 3 toastów',
    testID: 'burst',
    run: () => {
      showToast({ title: 'Pierwszy' })
      setTimeout(() => showToast({ title: 'Drugi', preset: 'none' }), 500)
      setTimeout(
        () => showToast({ title: 'Trzeci', preset: 'error' }),
        1000
      )
    },
  },
  { label: 'Ukryj wszystko', testID: 'dismiss', run: () => dismissAll() },
]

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
  const theme = dark ? darkTheme : lightTheme

  return (
    <View style={[styles.screen, theme.screen]}>
      <StatusBar style="auto" />
      <ScrollView contentContainerStyle={styles.content}>
        <Text style={[styles.title, theme.text]}>Better Toasts</Text>
        <Text style={[styles.subtitle, theme.muted]}>
          {Platform.OS} · {dark ? 'ciemny' : 'jasny'} motyw
        </Text>
        <DemoButtons items={demos} />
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
          <DemoButtons items={demos.slice(0, 5)} />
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
  content: { padding: 20, paddingTop: 120, gap: 12 },
  modal: { padding: 20, paddingTop: 40, gap: 12 },
  title: { fontSize: 28, fontWeight: '700' },
  subtitle: { fontSize: 15, marginBottom: 8 },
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
})

const lightTheme = StyleSheet.create({
  screen: { backgroundColor: '#f2f2f7' },
  modal: { backgroundColor: '#ffffff' },
  text: { color: '#111' },
  muted: { color: '#555' },
})

const darkTheme = StyleSheet.create({
  screen: { backgroundColor: '#000000' },
  modal: { backgroundColor: '#1c1c1e' },
  text: { color: '#fff' },
  muted: { color: '#aaa' },
})
