type ChunkCallback = (chunk: Int16Array) => void | Promise<void>;

type RecorderState = {
	audioContext: AudioContext | null;
	processor: ScriptProcessorNode | null;
	source: MediaStreamAudioSourceNode | null;
	stream: MediaStream | null;
	chunks: Int16Array[];
};

const PCM_SAMPLE_RATE = 16000;
const PROCESSOR_BUFFER_SIZE = 4096;

function mergeChunks(chunks: Int16Array[]) {
	const totalLength = chunks.reduce((sum, chunk) => sum + chunk.length, 0);
	const merged = new Int16Array(totalLength);
	let offset = 0;

	chunks.forEach((chunk) => {
		merged.set(chunk, offset);
		offset += chunk.length;
	});

	return merged;
}

function floatTo16BitPCM(input: Float32Array) {
	const output = new Int16Array(input.length);
	for (let i = 0; i < input.length; i += 1) {
		const sample = Math.max(-1, Math.min(1, input[i]));
		output[i] = sample < 0 ? sample * 0x8000 : sample * 0x7fff;
	}
	return output;
}

function encodeWav(samples: Int16Array, sampleRate = PCM_SAMPLE_RATE) {
	const buffer = new ArrayBuffer(44 + samples.length * 2);
	const view = new DataView(buffer);

	const writeString = (offset: number, value: string) => {
		for (let i = 0; i < value.length; i += 1) {
			view.setUint8(offset + i, value.charCodeAt(i));
		}
	};

	writeString(0, 'RIFF');
	view.setUint32(4, 36 + samples.length * 2, true);
	writeString(8, 'WAVE');
	writeString(12, 'fmt ');
	view.setUint32(16, 16, true);
	view.setUint16(20, 1, true);
	view.setUint16(22, 1, true);
	view.setUint32(24, sampleRate, true);
	view.setUint32(28, sampleRate * 2, true);
	view.setUint16(32, 2, true);
	view.setUint16(34, 16, true);
	writeString(36, 'data');
	view.setUint32(40, samples.length * 2, true);

	for (let i = 0; i < samples.length; i += 1) {
		view.setInt16(44 + i * 2, samples[i], true);
	}

	return buffer;
}

function cleanup(state: RecorderState) {
	state.processor?.disconnect();
	state.source?.disconnect();
	state.stream?.getTracks().forEach((track) => track.stop());

	if (state.audioContext && state.audioContext.state !== 'closed') {
		void state.audioContext.close();
	}

	state.audioContext = null;
	state.processor = null;
	state.source = null;
	state.stream = null;
}

export function usePcmRecorder() {
	const isRecording = ref(false);
	const state: RecorderState = {
		audioContext: null,
		processor: null,
		source: null,
		stream: null,
		chunks: [],
	};

	const reset = () => {
		state.chunks = [];
	};

	const start = async (onChunk?: ChunkCallback) => {
		reset();
		const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
		const audioContext = new AudioContext({ sampleRate: PCM_SAMPLE_RATE });
		const source = audioContext.createMediaStreamSource(stream);
		const processor = audioContext.createScriptProcessor(PROCESSOR_BUFFER_SIZE, 1, 1);

		processor.onaudioprocess = (event) => {
			const inputData = event.inputBuffer.getChannelData(0);
			const pcmChunk = floatTo16BitPCM(inputData);
			state.chunks.push(pcmChunk);
			if (onChunk) {
				void onChunk(new Int16Array(pcmChunk));
			}
		};

		source.connect(processor);
		processor.connect(audioContext.destination);

		state.audioContext = audioContext;
		state.processor = processor;
		state.source = source;
		state.stream = stream;
		isRecording.value = true;
	};

	const stop = async () => {
		if (!isRecording.value) {
			return new Blob([], { type: 'audio/wav' });
		}

		isRecording.value = false;
		cleanup(state);

		const merged = mergeChunks(state.chunks);
		const wavBuffer = encodeWav(merged);
		reset();
		return new Blob([wavBuffer], { type: 'audio/wav' });
	};

	const destroy = async () => {
		if (isRecording.value) {
			await stop();
			return;
		}
		cleanup(state);
		reset();
	};

	onBeforeUnmount(() => {
		void destroy();
	});

	return {
		isRecording,
		start,
		stop,
		destroy,
	};
}
