import { AnimatePresence, motion } from 'framer-motion';
import { ArrowRight, Check } from 'lucide-react';
import React, { Children, useLayoutEffect, useRef, useState } from 'react';

const stepVariants = {
  enter: (dir) => ({
    x: dir >= 0 ? 24 : -24,
    opacity: 0,
  }),
  center: {
    x: 0,
    opacity: 1,
  },
  exit: (dir) => ({
    x: dir >= 0 ? -24 : 24,
    opacity: 0,
  }),
};

export function AnimatedStepper({
  children,
  initialStep = 1,
  onStepChange = () => {},
  onFinalStepCompleted = () => {},
  stepCircleContainerClassName = '',
  stepContainerClassName = '',
  contentClassName = '',
  footerClassName = '',
  backButtonProps = {},
  nextButtonProps = {},
  backButtonText = 'Back',
  nextButtonText = 'Continue',
  completeButtonText = 'Complete',
  disableStepIndicators = false,
  renderStepIndicator,
  className = '',
  ...rest
}) {
  const stepsArray = Children.toArray(children);
  const totalSteps = stepsArray.length;
  const clampedInitial = Math.min(Math.max(initialStep, 1), Math.max(totalSteps, 1));
  const [currentStep, setCurrentStep] = useState(clampedInitial);
  const [direction, setDirection] = useState(0);

  const isCompleted = currentStep > totalSteps;
  const isLastStep = currentStep === totalSteps;

  const updateStep = (newStep) => {
    setCurrentStep(newStep);
    if (newStep > totalSteps) {
      onFinalStepCompleted();
    } else {
      onStepChange(newStep);
    }
  };

  const handleBack = () => {
    if (currentStep > 1) {
      setDirection(-1);
      updateStep(currentStep - 1);
    }
  };

  const handleNext = () => {
    if (!isLastStep) {
      setDirection(1);
      updateStep(currentStep + 1);
    }
  };

  const handleComplete = () => {
    setDirection(1);
    onFinalStepCompleted();
  };

  return (
    <div className={`w-full ${className}`} {...rest}>
      <div
        className={`w-full overflow-hidden rounded-3xl bg-white border border-[#ECEEF2] shadow-[0_18px_45px_-15px_rgba(15,23,42,0.12)] transition-all duration-300 hover:-translate-y-1 hover:border-[#F4BA4E] hover:shadow-md ${stepCircleContainerClassName}`}
      >
        {/* Step Indicators */}
        <div className={`flex w-full items-start px-6 pt-7 pb-2 sm:px-8 ${stepContainerClassName}`}>
          {stepsArray.map((stepChild, index) => {
            const stepNumber = index + 1;
            const isNotLastStep = index < totalSteps - 1;
            const stepLabel = stepChild?.props?.label;

            return (
              <React.Fragment key={stepNumber}>
                {renderStepIndicator ? (
                  renderStepIndicator({
                    step: stepNumber,
                    currentStep,
                    label: stepLabel,
                    onStepClick: (clicked) => {
                      setDirection(clicked > currentStep ? 1 : -1);
                      updateStep(clicked);
                    },
                  })
                ) : (
                  <StepIndicator
                    step={stepNumber}
                    label={stepLabel}
                    disableStepIndicators={disableStepIndicators}
                    currentStep={currentStep}
                    onClickStep={(clicked) => {
                      setDirection(clicked > currentStep ? 1 : -1);
                      updateStep(clicked);
                    }}
                  />
                )}
                {isNotLastStep && <StepConnector isComplete={currentStep > stepNumber} />}
              </React.Fragment>
            );
          })}
        </div>

        {/* Dynamic Height Slide Content */}
        <StepContentWrapper
          isCompleted={isCompleted}
          currentStep={currentStep}
          direction={direction}
          className={`px-6 sm:px-8 ${contentClassName}`}
        >
          {stepsArray[currentStep - 1]}
        </StepContentWrapper>

        {/* Footer Actions */}
        {!isCompleted && (
          <div className={`px-6 pb-7 pt-3 sm:px-8 ${footerClassName}`}>
            <div className={`flex items-center ${currentStep !== 1 ? 'justify-between' : 'justify-end'}`}>
              {currentStep !== 1 && (
                <button
                  type="button"
                  onClick={handleBack}
                  className="text-sm font-medium text-slate-500 transition-colors duration-200 hover:text-slate-900 cursor-pointer"
                  {...backButtonProps}
                >
                  {backButtonText}
                </button>
              )}
              <button
                type="button"
                onClick={isLastStep ? handleComplete : handleNext}
                className="group inline-flex h-10 items-center justify-center gap-1.5 rounded-full bg-[#F5A623] hover:bg-[#E09416] px-6 text-sm font-semibold tracking-tight text-white shadow-xs transition-all duration-300 active:scale-95 cursor-pointer"
                {...nextButtonProps}
              >
                <span>{isLastStep ? completeButtonText : nextButtonText}</span>
                <ArrowRight className="w-3.5 h-3.5 transition-transform duration-200 group-hover:translate-x-1" />
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}

function StepContentWrapper({ isCompleted, currentStep, direction, children, className = '' }) {
  const [parentHeight, setParentHeight] = useState(0);

  return (
    <motion.div
      style={{ position: 'relative', overflow: 'hidden' }}
      animate={{ height: isCompleted ? 0 : parentHeight > 0 ? parentHeight : 'auto' }}
      transition={{ type: 'spring', damping: 25, stiffness: 200 }}
      className={className}
    >
      <AnimatePresence initial={false} mode="wait" custom={direction}>
        {!isCompleted && (
          <SlideTransition
            key={currentStep}
            direction={direction}
            onHeightReady={setParentHeight}
          >
            {children}
          </SlideTransition>
        )}
      </AnimatePresence>
    </motion.div>
  );
}

function SlideTransition({ children, direction, onHeightReady }) {
  const containerRef = useRef(null);

  useLayoutEffect(() => {
    if (containerRef.current && containerRef.current.offsetHeight > 0) {
      onHeightReady(containerRef.current.offsetHeight);
    }
  }, [children, onHeightReady]);

  return (
    <motion.div
      ref={containerRef}
      custom={direction}
      variants={stepVariants}
      initial="enter"
      animate="center"
      exit="exit"
      transition={{
        x: { type: 'spring', stiffness: 300, damping: 30 },
        opacity: { duration: 0.2 },
      }}
      className="w-full"
    >
      {children}
    </motion.div>
  );
}

export function Step({ children, title }) {
  return (
    <div className="py-4">
      {title && <h3 className="mb-3 text-xl sm:text-2xl font-bold tracking-tight text-slate-900">{title}</h3>}
      <div className="text-slate-600 leading-relaxed">{children}</div>
    </div>
  );
}

function StepIndicator({ step, label, currentStep, onClickStep, disableStepIndicators = false }) {
  const status = currentStep === step ? 'active' : currentStep < step ? 'inactive' : 'complete';

  return (
    <button
      type="button"
      disabled={disableStepIndicators}
      onClick={() => !disableStepIndicators && onClickStep(step)}
      className={`relative flex flex-col items-center text-center group focus:outline-none min-w-[56px] ${
        !disableStepIndicators ? 'cursor-pointer' : 'cursor-default'
      }`}
    >
      <div className="relative flex items-center justify-center">
        <motion.div
          animate={status}
          variants={{
            inactive: {
              scale: 1,
              backgroundColor: '#F1F5F9',
              color: '#64748B',
              borderColor: '#E2E8F0',
            },
            active: {
              scale: 1.05,
              backgroundColor: '#FFFFFF',
              color: '#D97706',
              borderColor: '#F5A623',
            },
            complete: {
              scale: 1,
              backgroundColor: '#F5A623',
              color: '#FFFFFF',
              borderColor: '#F5A623',
            },
          }}
          transition={{ duration: 0.25 }}
          className="relative z-10 flex h-9 w-9 items-center justify-center rounded-full border-2 font-bold transition-colors duration-300"
        >
          {status === 'complete' ? (
            <Check className="h-4 w-4" />
          ) : (
            <span className="text-xs">{step}</span>
          )}
        </motion.div>

        {status === 'active' && (
          <motion.div
            layoutId="active-glow"
            className="absolute -inset-1.5 rounded-full bg-[#F5A623]/25 blur-[3px]"
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
          />
        )}
      </div>

      {label && (
        <span
          className={`mt-2 text-[11px] leading-tight transition-colors ${
            status === 'active' ? 'font-bold text-slate-900' : 'font-medium text-slate-500'
          }`}
        >
          {label}
        </span>
      )}
    </button>
  );
}

function StepConnector({ isComplete }) {
  return (
    <div className="relative mx-2 sm:mx-3 mt-[17px] h-[2px] flex-1 overflow-hidden rounded-full bg-[#ECEEF2]">
      <motion.div
        className="absolute inset-0 bg-[#F5A623] origin-left"
        initial={{ scaleX: 0 }}
        animate={{ scaleX: isComplete ? 1 : 0 }}
        transition={{ duration: 0.45, ease: [0.33, 1, 0.68, 1] }}
      />
    </div>
  );
}

export default AnimatedStepper;
