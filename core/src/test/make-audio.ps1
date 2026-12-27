# Records the spoken test phrases with the voices built into Windows (16 kHz mono, like the app).
param([string]$Out)
Add-Type -AssemblyName System.Speech
$format = New-Object System.Speech.AudioFormat.SpeechAudioFormatInfo(16000, [System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen, [System.Speech.AudioFormat.AudioChannel]::Mono)
$lines = [ordered]@{
  'cmd-flashlight' = 'turn on the flashlight'
  'cmd-volume'     = 'set the volume to fifty percent'
  'cmd-alarm'      = 'set an alarm for seven thirty a m'
  'cmd-timer'      = 'set a timer for ten minutes'
  'cmd-time'       = 'what time is it'
  'cmd-open'       = 'open the calculator'
  'cmd-call'       = 'call john smith'
  'cmd-message'    = 'send a message to john saying i am on my way'
  'cmd-remind'     = 'remind me to call the bank tomorrow at nine'
  'cmd-music'      = 'pause the music'
  'cmd-weather'    = 'what is the weather in london'
  'cmd-navigate'   = 'navigate to the airport'
  'cmd-maths'      = 'what is fifteen percent of two hundred and forty'
  'cmd-battery'    = 'how much battery do i have left'
  'cmd-resume'     = 'resume the music'
  'cmd-youtube'    = 'play bohemian rhapsody on youtube'
  'cmd-openplay'   = 'open youtube and play shape of you'
  'cmd-spotify'    = 'play yellow submarine on spotify'
  'cmd-pausespot'  = 'pause spotify'
  'wake-1'         = 'hey nova'
  'wake-2'         = 'hey nova'
  'name-1'         = 'nova'
  'name-2'         = 'nova.'
  'said-time'      = 'nova, what time is it'
  'said-light'     = 'hey nova, turn on the flashlight'
  'said-timer'     = 'nova, set a timer for ten minutes'
  'said-music'     = 'hey nova, pause the music'
  'talk-1'         = 'I told her we should never have moved over there, but nobody listens. Hey, no problem, we can go over the plan again on Monday. The weather has been lovely lately and the garden is finally growing.'
  'talk-2'         = 'Now over to the news. The minister said that the economy is recovering. Hey, now, that is not what I heard. In November the company will open a new office in Dover and another one in Genoa.'
  'talk-3'         = 'No, over there. Never mind. Now, a few more things before dinner. No, of course not. Another cup of tea would be nice.'
  'talk-4'         = 'We drove through Nova Scotia last summer. It was in November, I think. Moving over to the coast was a good idea.'
}
$voices = 'Microsoft David Desktop', 'Microsoft Zira Desktop'
foreach ($v in $voices) {
  $tag = if ($v -match 'David') { 'david' } else { 'zira' }
  $synth = New-Object System.Speech.Synthesis.SpeechSynthesizer
  $synth.SelectVoice($v)
  foreach ($key in $lines.Keys) {
    $synth.SetOutputToWaveFile((Join-Path $Out "$key-$tag.wav"), $format)
    $synth.Speak($lines[$key])
  }
  $synth.Dispose()
}
